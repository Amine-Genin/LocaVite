import { CommonModule } from '@angular/common';
import { Component, EventEmitter, Input, Output, inject, signal } from '@angular/core';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { LocalizedDatePipe } from '../../../core/i18n/localized-date.pipe';
import { BadgeTone, StatusBadgeComponent } from '../../../shared/components/status-badge/status-badge.component';
import { OcrAnalyzeResponse, OcrConfirmPayload, OcrDocumentType } from '../models/ocr.model';
import { DocumentStatus, DocumentType, UserDocument } from '../models/user.model';
import { OcrResultComponent } from '../ocr-result/ocr-result.component';
import { OcrService } from '../services/ocr.service';
import { UserService } from '../services/user.service';

@Component({
  selector: 'app-document-uploader',
  standalone: true,
  imports: [
    CommonModule,
    TranslateModule,
    LocalizedDatePipe,
    MatSnackBarModule,
    StatusBadgeComponent,
    OcrResultComponent,
  ],
  templateUrl: './document-uploader.component.html',
  styleUrl: './document-uploader.component.scss',
})
export class DocumentUploaderComponent {
  private readonly userService = inject(UserService);
  private readonly ocrService = inject(OcrService);
  private readonly snackBar = inject(MatSnackBar);
  private readonly translate = inject(TranslateService, { optional: true });

  private readonly ALLOWED_TYPES = ['application/pdf', 'image/jpeg', 'image/jpg', 'image/png'];
  private readonly MAX_SIZE = 5 * 1024 * 1024;

  @Input({ required: true }) type!: DocumentType;
  @Input({ required: true }) labelKey!: string;
  @Input() fallbackLabel = '';
  @Input() document: UserDocument | undefined;
  @Input() profileFirstName = '';
  @Input() profileLastName = '';
  @Input() savingProfile = false;

  @Output() documentUploaded = new EventEmitter<UserDocument>();
  @Output() ocrConfirmed = new EventEmitter<OcrConfirmPayload>();

  readonly dragOver = signal(false);
  readonly uploading = signal(false);
  readonly analyzing = signal(false);
  readonly ocrResult = signal<OcrAnalyzeResponse | null>(null);
  readonly ocrError = signal('');

  onDragOver(e: DragEvent): void {
    e.preventDefault();
    e.stopPropagation();
    if (e.dataTransfer) {
      e.dataTransfer.dropEffect = 'copy';
    }
    this.dragOver.set(true);
  }

  onDragLeave(e: DragEvent): void {
    e.preventDefault();
    e.stopPropagation();
    this.dragOver.set(false);
  }

  onDrop(e: DragEvent): void {
    e.preventDefault();
    e.stopPropagation();
    this.dragOver.set(false);
    const file = e.dataTransfer?.files?.[0];
    if (file) {
      this.handleFile(file);
    }
  }

  onFileSelected(e: Event): void {
    const input = e.target as HTMLInputElement;
    const file = input.files?.[0];
    if (file) {
      this.handleFile(file);
      input.value = '';
    }
  }

  handleFile(file: File): void {
    const fileType = (file.type || '').toLowerCase();
    const fileName = (file.name || '').toLowerCase();
    const isAllowed = this.ALLOWED_TYPES.includes(fileType) || /\.(pdf|jpg|jpeg|png)$/i.test(fileName);

    if (!isAllowed) {
      this.toast(this.t('PROFILE.FORMAT_ERROR', 'Format non autorisé. Formats acceptés : PDF, JPG, PNG.'));
      return;
    }
    if (file.size > this.MAX_SIZE) {
      this.toast(this.t('PROFILE.SIZE_ERROR', 'Le fichier dépasse la taille maximale de 5 Mo.'));
      return;
    }

    const previous = this.document;
    this.uploading.set(true);
    this.ocrResult.set(null);
    this.ocrError.set('');

    this.userService.uploadDocument(this.type, file).subscribe({
      next: (doc) => {
        this.uploading.set(false);
        this.documentUploaded.emit(doc);
        this.toast(this.t('PROFILE.UPLOAD_SUCCESS', 'Document envoyé.'));
        if (previous && previous.id !== doc.id) {
          this.userService.deleteDocument(previous.id).subscribe({ error: () => {} });
        }
        this.runOcrAnalysis(file, doc);
      },
      error: (err) => {
        this.uploading.set(false);
        this.toast(this.errorMessage(err, this.t('PROFILE.UPLOAD_ERROR', "Échec de l'envoi du document.")));
      },
    });
  }

  onConfirmOcr(payload: OcrConfirmPayload): void {
    this.ocrConfirmed.emit(payload);
  }

  statusTone(s: DocumentStatus | string): BadgeTone {
    const key = (s || '').toLowerCase();
    const map: Record<string, BadgeTone> = {
      pending: 'warning',
      validated: 'success',
      rejected: 'error',
    };
    return map[key] || 'info';
  }

  statusLabel(s: DocumentStatus | string): string {
    const key = (s || '').toLowerCase();
    const labelKeyMap: Record<string, string> = {
      pending: 'PROFILE.STATUS_PENDING',
      validated: 'PROFILE.STATUS_VALIDATED',
      rejected: 'PROFILE.STATUS_REJECTED',
    };
    const fallbackMap: Record<string, string> = {
      pending: 'En attente',
      validated: 'Validé',
      rejected: 'Rejeté',
    };
    if (labelKeyMap[key]) {
      return this.t(labelKeyMap[key], fallbackMap[key]);
    }
    return s;
  }

  private runOcrAnalysis(file: File, doc: UserDocument): void {
    this.analyzing.set(true);
    this.ocrError.set('');

    this.ocrService
      .analyze(file, {
        documentId: doc.id,
        type: this.type.toUpperCase() as OcrDocumentType,
        nom: this.profileLastName || undefined,
        prenom: this.profileFirstName || undefined,
      })
      .subscribe({
        next: (result) => {
          this.analyzing.set(false);
          this.ocrResult.set(result);
          if (result.confiance < 0.7 || result.verificationManuelleRequise) {
            this.toast(this.t('OCR.MANUAL_VERIFICATION_REQUIRED', 'Vérification manuelle nécessaire'));
          }
        },
        error: (err) => {
          this.analyzing.set(false);
          const msg = this.errorMessage(
            err,
            this.t('OCR.READ_ERROR', 'Document illisible ou non reconnu. Vérification manuelle nécessaire.'),
          );
          this.ocrError.set(msg);
          this.toast(msg);
        },
      });
  }

  private errorMessage(err: unknown, fallback: string): string {
    const errorObj = err as { error?: { errors?: Record<string, string>; message?: string } };
    if (errorObj?.error?.errors && typeof errorObj.error.errors === 'object') {
      const messages = Object.values(errorObj.error.errors).filter(Boolean);
      if (messages.length > 0) {
        return messages.join(', ');
      }
    }
    return errorObj?.error?.message ?? fallback;
  }

  private toast(msg: string): void {
    const okLabel = this.t('COMMON.OK', 'OK');
    this.snackBar.open(msg, okLabel, { duration: 4000 });
  }

  private t(key: string, fallback: string): string {
    if (this.translate) {
      const val = this.translate.instant(key);
      if (val && val !== key) {
        return val;
      }
    }
    return fallback;
  }
}
