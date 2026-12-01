import { Component, Inject, Input, OnInit, Optional, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatChipsModule } from '@angular/material/chips';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar } from '@angular/material/snack-bar';
import { TranslateModule, TranslateService } from '@ngx-translate/core';

import { AdminUser, AdminUserDocument } from '../models/admin-user.model';
import { AdminUserService } from '../services/admin-user.service';
import { setupAdminUsersFallbackTranslations } from '../admin-users.constants';

export interface DocumentViewerData {
  user?: AdminUser;
  documents?: AdminUserDocument[];
  selectedDocumentId?: number;
}

export interface DocumentViewerResult {
  updated: boolean;
  documents: AdminUserDocument[];
}

@Component({
  selector: 'app-document-viewer',
  standalone: true,
  imports: [
    CommonModule,
    MatDialogModule,
    MatButtonModule,
    MatIconModule,
    MatChipsModule,
    MatProgressSpinnerModule,
    TranslateModule,
  ],
  template: `
    <div class="doc-viewer-dialog" data-testid="document-viewer-modal" data-cy="document-viewer-modal">
      <div class="viewer-header">
        <h2 mat-dialog-title class="modal-title">
          <mat-icon color="primary">verified_user</mat-icon>
          <span>{{ 'ADMIN_USERS.MODALS.DOC_VIEWER_TITLE' | translate }}</span>
          @if (userName) {
            <span class="user-tag">— {{ userName }}</span>
          }
        </h2>
        <button mat-icon-button type="button" (click)="close()" aria-label="Fermer" data-cy="btn-close-viewer">
          <mat-icon>close</mat-icon>
        </button>
      </div>

      <mat-dialog-content class="viewer-content">
        @if (documentsList().length === 0) {
          <div class="empty-docs" data-testid="empty-docs-viewer">
            <mat-icon>folder_off</mat-icon>
            <p>{{ 'ADMIN_USERS.MODALS.NO_DOCUMENTS' | translate }}</p>
          </div>
        } @else {
          <!-- Sélecteur de document -->
          <div class="doc-selector" data-cy="doc-selector-tabs">
            @for (doc of documentsList(); track doc.id) {
              <button
                type="button"
                class="doc-pill"
                [class.active]="activeDocument()?.id === doc.id"
                (click)="selectDocument(doc)"
                [attr.data-testid]="'doc-tab-' + doc.id"
                [attr.data-cy]="'doc-tab-' + doc.type"
              >
                <mat-icon>{{ isPdf(doc) ? 'picture_as_pdf' : 'image' }}</mat-icon>
                <span>{{ doc.type }}</span>
                <span class="mini-status" [ngClass]="'status-' + doc.status.toLowerCase()">
                  {{ doc.status }}
                </span>
              </button>
            }
          </div>

          @if (activeDocument(); as doc) {
            <div class="doc-toolbar">
              <div class="doc-meta">
                <mat-chip [ngClass]="'chip-' + doc.status.toLowerCase()" data-testid="viewer-doc-status">
                  {{ doc.status }}
                </mat-chip>
                @if (doc.uploadedAt) {
                  <span class="meta-date">{{ doc.uploadedAt | date: 'dd/MM/yyyy HH:mm' }}</span>
                }
              </div>

              <div class="viewer-controls">
                @if (!isPdf(doc)) {
                  <button mat-icon-button type="button" (click)="zoomOut()" [title]="'ADMIN_USERS.MODALS.ZOOM_OUT' | translate">
                    <mat-icon>zoom_out</mat-icon>
                  </button>
                  <button mat-icon-button type="button" (click)="zoomIn()" [title]="'ADMIN_USERS.MODALS.ZOOM_IN' | translate">
                    <mat-icon>zoom_in</mat-icon>
                  </button>
                  <button mat-icon-button type="button" (click)="rotate()" [title]="'ADMIN_USERS.MODALS.ROTATE' | translate">
                    <mat-icon>rotate_right</mat-icon>
                  </button>
                }
                @if (doc.url) {
                  <a
                    mat-stroked-button
                    [href]="doc.url"
                    target="_blank"
                    rel="noopener noreferrer"
                    data-cy="btn-open-doc-external"
                  >
                    <mat-icon>open_in_new</mat-icon>
                    <span>{{ 'ADMIN_USERS.MODALS.OPEN_NEW_TAB' | translate }}</span>
                  </a>
                }
              </div>
            </div>

            <div class="preview-frame" data-testid="doc-preview-frame">
              @if (!doc.url) {
                <div class="no-preview">
                  <mat-icon>broken_image</mat-icon>
                  <p>Aperçu indisponible (URL non fournie)</p>
                </div>
              } @else if (isPdf(doc)) {
                <iframe
                  class="pdf-frame"
                  [src]="safePdfUrl(doc.url)"
                  title="Document PDF"
                  data-testid="pdf-iframe"
                ></iframe>
              } @else {
                <div class="image-stage">
                  <img
                    class="doc-image"
                    [src]="doc.url"
                    [alt]="doc.type"
                    [style.transform]="'scale(' + zoomLevel() + ') rotate(' + rotationDeg() + 'deg)'"
                    data-testid="doc-image-preview"
                  />
                </div>
              }
            </div>
          }
        }
      </mat-dialog-content>

      @if (activeDocument(); as doc) {
        <mat-dialog-actions align="end" class="viewer-actions">
          <button
            mat-stroked-button
            color="warn"
            type="button"
            [disabled]="verifying() || doc.status === 'REJECTED'"
            (click)="verify('REJECTED')"
            data-testid="btn-reject-doc"
            data-cy="btn-reject-doc"
          >
            <mat-icon>cancel</mat-icon>
            <span>{{ 'ADMIN_USERS.MODALS.REJECT_DOC' | translate }}</span>
          </button>

          <button
            mat-flat-button
            color="primary"
            type="button"
            [disabled]="verifying() || doc.status === 'VALIDATED'"
            (click)="verify('VALIDATED')"
            data-testid="btn-validate-doc"
            data-cy="btn-validate-doc"
          >
            <mat-icon>check_circle</mat-icon>
            <span>{{ 'ADMIN_USERS.MODALS.VALIDATE_DOC' | translate }}</span>
          </button>
        </mat-dialog-actions>
      }
    </div>
  `,
  styles: [
    `
      .doc-viewer-dialog {
        width: 100%;
        min-width: 320px;
      }
      .viewer-header {
        display: flex;
        align-items: center;
        justify-content: space-between;
        padding-inline-end: 8px;
      }
      .modal-title {
        display: flex;
        align-items: center;
        gap: 8px;
        margin: 0;
        font-size: 1.2rem;
        font-weight: 700;
      }
      .user-tag {
        font-weight: 500;
        color: #64748b;
        font-size: 0.95rem;
      }
      .viewer-content {
        display: flex;
        flex-direction: column;
        gap: 12px;
      }
      .doc-selector {
        display: flex;
        flex-wrap: wrap;
        gap: 8px;
      }
      .doc-pill {
        display: inline-flex;
        align-items: center;
        gap: 6px;
        padding: 6px 12px;
        border-radius: 999px;
        border: 1px solid #cbd5e1;
        background: #f8fafc;
        cursor: pointer;
        font-weight: 600;
        font-size: 13px;

        &.active {
          border-color: var(--c-primary, #b4532a);
          background: rgba(180, 83, 42, 0.1);
          color: var(--c-primary, #b4532a);
        }
      }
      .mini-status {
        font-size: 11px;
        padding: 1px 6px;
        border-radius: 999px;
      }
      .status-pending {
        background: #fef3c7;
        color: #92400e;
      }
      .status-validated {
        background: #d1fae5;
        color: #065f46;
      }
      .status-rejected {
        background: #fee2e2;
        color: #991b1b;
      }
      .doc-toolbar {
        display: flex;
        flex-wrap: wrap;
        justify-content: space-between;
        align-items: center;
        gap: 10px;
      }
      .doc-meta,
      .viewer-controls {
        display: flex;
        align-items: center;
        gap: 8px;
      }
      .meta-date {
        font-size: 13px;
        color: #64748b;
      }
      .preview-frame {
        background: #0f172a;
        border-radius: 10px;
        min-height: 380px;
        max-height: 62vh;
        overflow: auto;
        display: flex;
        align-items: center;
        justify-content: center;
      }
      .pdf-frame {
        width: 100%;
        height: 58vh;
        border: none;
        background: #ffffff;
      }
      .image-stage {
        padding: 16px;
        display: flex;
        align-items: center;
        justify-content: center;
      }
      .doc-image {
        max-width: 100%;
        max-height: 56vh;
        object-fit: contain;
        transition: transform 0.2s ease;
      }
      .empty-docs,
      .no-preview {
        display: flex;
        flex-direction: column;
        align-items: center;
        justify-content: center;
        padding: 48px 16px;
        color: #94a3b8;
        gap: 8px;
      }
      .chip-pending {
        background-color: #fef3c7 !important;
        color: #92400e !important;
      }
      .chip-validated {
        background-color: #d1fae5 !important;
        color: #065f46 !important;
      }
      .chip-rejected {
        background-color: #fee2e2 !important;
        color: #991b1b !important;
      }
      .viewer-actions {
        gap: 8px;
        padding-top: 8px;
      }
    `,
  ],
})
export class DocumentViewerComponent implements OnInit {
  private readonly adminUserService = inject(AdminUserService);
  private readonly sanitizer = inject(DomSanitizer);
  private readonly snackBar = inject(MatSnackBar);
  private readonly translate = inject(TranslateService, { optional: true });

  @Input() documents: AdminUserDocument[] = [];
  @Input() userName = '';

  readonly documentsList = signal<AdminUserDocument[]>([]);
  readonly activeDocument = signal<AdminUserDocument | null>(null);
  readonly verifying = signal(false);
  readonly zoomLevel = signal(1);
  readonly rotationDeg = signal(0);
  private hasChanges = false;

  constructor(
    @Optional() public readonly dialogRef?: MatDialogRef<DocumentViewerComponent, DocumentViewerResult>,
    @Optional() @Inject(MAT_DIALOG_DATA) public readonly data?: DocumentViewerData,
  ) {
    setupAdminUsersFallbackTranslations(this.translate);
  }

  ngOnInit(): void {
    const docs = this.data?.documents ?? this.data?.user?.documents ?? this.documents ?? [];
    if (this.data?.user && !this.userName) {
      this.userName = `${this.data.user.prenom} ${this.data.user.nom}`.trim();
    }
    this.documentsList.set([...docs]);
    if (docs.length > 0) {
      const target = this.data?.selectedDocumentId
        ? docs.find((d) => d.id === this.data?.selectedDocumentId) ?? docs[0]
        : docs[0];
      this.selectDocument(target);
    }
  }

  selectDocument(doc: AdminUserDocument): void {
    this.activeDocument.set(doc);
    this.zoomLevel.set(1);
    this.rotationDeg.set(0);
  }

  isPdf(doc: AdminUserDocument): boolean {
    const candidate = `${doc.path || ''} ${doc.url || ''}`.toLowerCase();
    return candidate.includes('.pdf');
  }

  safePdfUrl(url: string): SafeResourceUrl {
    return this.sanitizer.bypassSecurityTrustResourceUrl(url);
  }

  zoomIn(): void {
    this.zoomLevel.update((z) => Math.min(2.5, Number((z + 0.25).toFixed(2))));
  }

  zoomOut(): void {
    this.zoomLevel.update((z) => Math.max(0.5, Number((z - 0.25).toFixed(2))));
  }

  rotate(): void {
    this.rotationDeg.update((deg) => (deg + 90) % 360);
  }

  verify(status: 'VALIDATED' | 'REJECTED'): void {
    const current = this.activeDocument();
    if (!current || this.verifying()) return;

    this.verifying.set(true);
    this.adminUserService.verifyDocument(current.id, status).subscribe({
      next: (updated) => {
        this.hasChanges = true;
        this.documentsList.update((list) =>
          list.map((d) => (d.id === current.id ? { ...d, ...updated, status: updated.status ?? status } : d)),
        );
        const refreshed = this.documentsList().find((d) => d.id === current.id) ?? null;
        this.activeDocument.set(refreshed);
        this.verifying.set(false);
        this.snackBar.open(
          status === 'VALIDATED' ? 'Document validé avec succès.' : 'Document rejeté.',
          'OK',
          { duration: 3000 },
        );
      },
      error: () => {
        this.verifying.set(false);
        this.snackBar.open('Erreur lors de la vérification du document.', 'Fermer', { duration: 4000 });
      },
    });
  }

  close(): void {
    this.dialogRef?.close({
      updated: this.hasChanges,
      documents: this.documentsList(),
    });
  }
}
