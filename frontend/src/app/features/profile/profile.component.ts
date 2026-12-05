import { Component, OnInit, QueryList, ViewChildren, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { TranslateModule, TranslateService } from '@ngx-translate/core';

import { UserService } from './services/user.service';
import { AuthService } from '../../core/auth/auth.service';
import { DocumentStatus, DocumentType, User, UserDocument } from './models/user.model';
import { OcrConfirmPayload } from './models/ocr.model';
import { BadgeTone } from '../../shared/components/status-badge/status-badge.component';
import { LanguageSwitcherComponent } from '../../shared/components/language-switcher/language-switcher.component';
import { LocalizedDatePipe } from '../../core/i18n/localized-date.pipe';
import { DocumentUploaderComponent } from './document-uploader/document-uploader.component';

@Component({
  selector: 'app-profile',
  standalone: true,
  imports: [
    RouterLink,
    LocalizedDatePipe,
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatSnackBarModule,
    TranslateModule,
    LanguageSwitcherComponent,
    DocumentUploaderComponent,
  ],
  templateUrl: './profile.component.html',
  styleUrl: './profile.component.scss',
})
export class ProfileComponent implements OnInit {
  private readonly userService = inject(UserService);
  private readonly authService = inject(AuthService);
  private readonly snackBar = inject(MatSnackBar);
  private readonly fb = inject(FormBuilder);
  private readonly translate = inject(TranslateService, { optional: true });

  @ViewChildren(DocumentUploaderComponent)
  uploaders?: QueryList<DocumentUploaderComponent>;

  user = signal<User | null>(null);
  loading = signal(true);
  saving = signal(false);

  documentTypes: { value: DocumentType; labelKey: string; fallbackLabel: string }[] = [
    { value: 'permis', labelKey: 'PROFILE.DOC_PERMIS', fallbackLabel: 'Permis de conduire' },
    { value: 'cin', labelKey: 'PROFILE.DOC_CIN', fallbackLabel: 'CIN' },
    { value: 'passeport', labelKey: 'PROFILE.DOC_PASSPORT', fallbackLabel: 'Passeport' },
  ];

  form = this.fb.nonNullable.group({
    lastName: ['', Validators.required],
    firstName: ['', Validators.required],
    phone: ['', [Validators.required, Validators.pattern(/^(\+212|0)[5-7]\d{8}$/)]],
  });

  ngOnInit(): void {
    this.loadProfile();
  }

  loadProfile(): void {
    this.loading.set(true);
    this.userService.getProfile().subscribe({
      next: (u) => {
        this.user.set(u);
        this.form.patchValue(u);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.toast(this.t('PROFILE.LOAD_ERROR_TOAST', 'Erreur de chargement du profil.'));
      },
    });
  }

  save(): void {
    if (this.form.invalid) return;
    this.saving.set(true);
    this.userService.updateProfile(this.form.getRawValue()).subscribe({
      next: (u) => {
        this.user.set(u);
        this.form.patchValue(u);
        this.saving.set(false);
        this.toast(this.t('PROFILE.UPDATE_SUCCESS', 'Profil mis à jour.'));
      },
      error: (err) => {
        this.saving.set(false);
        this.toast(this.errorMessage(err, this.t('PROFILE.UPDATE_ERROR', 'Échec de la mise à jour.')));
      },
    });
  }

  logout(): void {
    this.authService.logout();
  }

  isAdminOrAgency(): boolean {
    const role = this.user()?.role?.toUpperCase();
    return role === 'AGENCE' || role === 'ADMIN';
  }

  docOf(type: DocumentType): UserDocument | undefined {
    return this.user()?.documents.find((d) => d.type === type);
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

  onFileSelected(e: Event, type: DocumentType): void {
    const targetUploader = this.uploaders?.find((uploader) => uploader.type === type);
    if (targetUploader) {
      targetUploader.onFileSelected(e);
    }
  }

  onDocumentUploaded(doc: UserDocument): void {
    const u = this.user();
    if (u) {
      this.user.set({ ...u, documents: [...u.documents.filter((d) => d.type !== doc.type), doc] });
    }
  }

  onOcrConfirmed(payload: OcrConfirmPayload): void {
    const nom = typeof payload.champs['nom'] === 'string' ? payload.champs['nom'].trim() : '';
    const prenom = typeof payload.champs['prenom'] === 'string' ? payload.champs['prenom'].trim() : '';

    if (nom) {
      this.form.controls.lastName.setValue(nom);
    }
    if (prenom) {
      this.form.controls.firstName.setValue(prenom);
    }

    if (this.form.valid) {
      this.saving.set(true);
      this.userService.updateProfile(this.form.getRawValue()).subscribe({
        next: (u) => {
          this.user.set(u);
          this.form.patchValue(u);
          this.saving.set(false);
          this.toast(this.t('OCR.CONFIRM_SUCCESS', 'Informations confirmées et enregistrées.'));
        },
        error: (err) => {
          this.saving.set(false);
          this.toast(this.errorMessage(err, this.t('PROFILE.UPDATE_ERROR', 'Échec de la mise à jour.')));
        },
      });
    } else {
      this.toast(this.t('OCR.CONFIRM_LOCAL', 'Informations confirmées.'));
    }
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
