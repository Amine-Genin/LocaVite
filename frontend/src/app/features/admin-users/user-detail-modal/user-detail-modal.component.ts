import { Component, Inject, OnInit, Optional, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatTabsModule } from '@angular/material/tabs';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatChipsModule } from '@angular/material/chips';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { TranslateModule, TranslateService } from '@ngx-translate/core';

import { AdminUser, AdminUserDocument, AuditLogEntry } from '../models/admin-user.model';
import { AdminUserService } from '../services/admin-user.service';
import { DocumentViewerComponent, DocumentViewerResult } from '../document-viewer/document-viewer.component';
import { setupAdminUsersFallbackTranslations } from '../admin-users.constants';

export interface UserDetailModalData {
  user: AdminUser;
  initialTab?: number;
}

export interface UserDetailModalResult {
  updated?: boolean;
  action?: 'editRoles' | 'toggleStatus' | 'delete';
}

@Component({
  selector: 'app-user-detail-modal',
  standalone: true,
  imports: [
    CommonModule,
    MatDialogModule,
    MatTabsModule,
    MatButtonModule,
    MatIconModule,
    MatChipsModule,
    MatProgressSpinnerModule,
    TranslateModule,
  ],
  template: `
    <div class="user-detail-modal" data-testid="user-detail-modal" data-cy="user-detail-modal">
      <div class="modal-header">
        <div class="header-identity">
          <div class="avatar-lg">{{ initials }}</div>
          <div>
            <h2 class="user-title">{{ user().prenom }} {{ user().nom }}</h2>
            <div class="user-sub">
              <span>{{ user().email }}</span>
              <mat-chip class="status-chip" [ngClass]="user().active ? 'chip-active' : 'chip-inactive'">
                {{ (user().active ? 'ADMIN_USERS.TABLE.ACTIVE' : 'ADMIN_USERS.TABLE.INACTIVE') | translate }}
              </mat-chip>
            </div>
          </div>
        </div>
        <button mat-icon-button type="button" (click)="close()" aria-label="Fermer" data-cy="btn-close-detail">
          <mat-icon>close</mat-icon>
        </button>
      </div>

      <mat-dialog-content class="modal-body">
        <mat-tab-group [selectedIndex]="selectedTabIndex()" (selectedIndexChange)="onTabChange($event)">
          <!-- Onglet 1 : Informations -->
          <mat-tab [label]="'ADMIN_USERS.MODALS.TAB_PROFILE' | translate">
            <div class="tab-panel">
              <div class="info-grid">
                <div class="info-item">
                  <span class="label">ID</span>
                  <span class="value">#{{ user().id }}</span>
                </div>
                <div class="info-item">
                  <span class="label">{{ 'ADMIN_USERS.TABLE.PHONE' | translate }}</span>
                  <span class="value">{{ user().telephone || '-' }}</span>
                </div>
                <div class="info-item">
                  <span class="label">{{ 'ADMIN_USERS.TABLE.CREATED_AT' | translate }}</span>
                  <span class="value">{{ user().createdAt | date: 'dd/MM/yyyy HH:mm' }}</span>
                </div>
                <div class="info-item">
                  <span class="label">{{ 'ADMIN_USERS.TABLE.ROLES' | translate }}</span>
                  <div class="roles-row">
                    @for (role of user().roles; track role) {
                      <mat-chip class="role-chip">{{ role }}</mat-chip>
                    }
                  </div>
                </div>
              </div>
            </div>
          </mat-tab>

          <!-- Onglet 2 : Documents -->
          <mat-tab [label]="'ADMIN_USERS.MODALS.TAB_DOCUMENTS' | translate">
            <div class="tab-panel">
              @if (user().documents.length === 0) {
                <div class="empty-block">
                  <mat-icon>folder_off</mat-icon>
                  <p>{{ 'ADMIN_USERS.MODALS.NO_DOCUMENTS' | translate }}</p>
                </div>
              } @else {
                <div class="docs-list">
                  @for (doc of user().documents; track doc.id) {
                    <div class="doc-row" [attr.data-testid]="'detail-doc-' + doc.id">
                      <div class="doc-info">
                        <mat-icon>{{ isPdf(doc) ? 'picture_as_pdf' : 'image' }}</mat-icon>
                        <div>
                          <div class="doc-type">{{ doc.type }}</div>
                          <div class="doc-date">{{ doc.uploadedAt | date: 'dd/MM/yyyy HH:mm' }}</div>
                        </div>
                      </div>
                      <div class="doc-actions">
                        <mat-chip [ngClass]="'chip-' + doc.status.toLowerCase()">{{ doc.status }}</mat-chip>
                        <button
                          mat-stroked-button
                          type="button"
                          (click)="openDocumentViewer(doc)"
                          data-cy="btn-inspect-doc"
                        >
                          <mat-icon>visibility</mat-icon>
                          <span>{{ 'ADMIN_USERS.ACTIONS.VERIFY_DOCS' | translate }}</span>
                        </button>
                      </div>
                    </div>
                  }
                </div>
              }
            </div>
          </mat-tab>

          <!-- Onglet 3 : Historique Audit -->
          <mat-tab [label]="'ADMIN_USERS.MODALS.TAB_AUDIT' | translate">
            <div class="tab-panel" data-testid="audit-history-panel">
              @if (loadingAudit()) {
                <div class="loading-block">
                  <mat-progress-spinner mode="indeterminate" [diameter]="32"></mat-progress-spinner>
                  <span>{{ 'ADMIN_USERS.MODALS.AUDIT_LOADING' | translate }}</span>
                </div>
              } @else if (auditLogs().length === 0) {
                <div class="empty-block" data-testid="audit-empty">
                  <mat-icon>history</mat-icon>
                  <p>{{ 'ADMIN_USERS.MODALS.AUDIT_EMPTY' | translate }}</p>
                </div>
              } @else {
                <div class="audit-list">
                  @for (entry of auditLogs(); track entry.id) {
                    <div class="audit-item" [attr.data-testid]="'audit-item-' + entry.id">
                      <div class="audit-top">
                        <span class="audit-action">{{ entry.action }}</span>
                        <span class="audit-time">{{ entry.timestamp | date: 'dd/MM/yyyy HH:mm:ss' }}</span>
                      </div>
                      <div class="audit-meta">
                        <span>{{ entry.entity }} #{{ entry.entityId || '-' }}</span>
                        @if (entry.ip) {
                          <span>· IP: {{ entry.ip }}</span>
                        }
                      </div>
                      @if (entry.details) {
                        <div class="audit-details">{{ entry.details }}</div>
                      }
                    </div>
                  }
                </div>
              }
            </div>
          </mat-tab>
        </mat-tab-group>
      </mat-dialog-content>

      <mat-dialog-actions align="end">
        <button mat-button type="button" (click)="triggerAction('editRoles')" data-cy="detail-edit-roles">
          <mat-icon>manage_accounts</mat-icon>
          <span>{{ 'ADMIN_USERS.ACTIONS.EDIT_ROLES' | translate }}</span>
        </button>
        <button mat-button type="button" (click)="close()" data-cy="detail-close">
          {{ 'ADMIN_USERS.MODALS.CLOSE' | translate }}
        </button>
      </mat-dialog-actions>
    </div>
  `,
  styles: [
    `
      .user-detail-modal {
        min-width: 340px;
        max-width: 680px;
      }
      .modal-header {
        display: flex;
        align-items: center;
        justify-content: space-between;
        padding: 16px 20px 8px;
      }
      .header-identity {
        display: flex;
        align-items: center;
        gap: 14px;
      }
      .avatar-lg {
        width: 48px;
        height: 48px;
        border-radius: 50%;
        background: var(--c-navy, #142e45);
        color: #ffffff;
        display: flex;
        align-items: center;
        justify-content: center;
        font-weight: 700;
        font-size: 18px;
      }
      .user-title {
        margin: 0;
        font-size: 1.25rem;
        font-weight: 700;
      }
      .user-sub {
        display: flex;
        align-items: center;
        gap: 8px;
        font-size: 13px;
        color: #64748b;
        margin-top: 2px;
      }
      .tab-panel {
        padding: 16px 4px;
      }
      .info-grid {
        display: grid;
        grid-template-columns: repeat(2, 1fr);
        gap: 14px;
      }
      .info-item {
        display: flex;
        flex-direction: column;
        gap: 4px;
      }
      .label {
        font-size: 12px;
        font-weight: 600;
        text-transform: uppercase;
        color: #64748b;
      }
      .value {
        font-size: 14px;
        font-weight: 500;
        color: #0f172a;
      }
      .roles-row {
        display: flex;
        flex-wrap: wrap;
        gap: 6px;
      }
      .docs-list,
      .audit-list {
        display: flex;
        flex-direction: column;
        gap: 10px;
      }
      .doc-row,
      .audit-item {
        padding: 12px;
        border: 1px solid #e2e8f0;
        border-radius: 10px;
        background: #f8fafc;
      }
      .doc-row {
        display: flex;
        justify-content: space-between;
        align-items: center;
        gap: 10px;
        flex-wrap: wrap;
      }
      .doc-info,
      .doc-actions {
        display: flex;
        align-items: center;
        gap: 10px;
      }
      .doc-type {
        font-weight: 600;
      }
      .doc-date {
        font-size: 12px;
        color: #64748b;
      }
      .audit-top {
        display: flex;
        justify-content: space-between;
        gap: 8px;
        margin-bottom: 4px;
      }
      .audit-action {
        font-weight: 700;
        font-size: 13px;
        color: var(--c-navy, #142e45);
      }
      .audit-time,
      .audit-meta {
        font-size: 12px;
        color: #64748b;
      }
      .audit-details {
        margin-top: 6px;
        font-family: monospace;
        font-size: 12px;
        color: #334155;
        word-break: break-word;
      }
      .empty-block,
      .loading-block {
        display: flex;
        flex-direction: column;
        align-items: center;
        justify-content: center;
        padding: 32px 16px;
        gap: 8px;
        color: #64748b;
      }
      .chip-active,
      .chip-validated {
        background-color: #d1fae5 !important;
        color: #065f46 !important;
      }
      .chip-inactive,
      .chip-rejected {
        background-color: #fee2e2 !important;
        color: #991b1b !important;
      }
      .chip-pending {
        background-color: #fef3c7 !important;
        color: #92400e !important;
      }
    `,
  ],
})
export class UserDetailModalComponent implements OnInit {
  private readonly adminUserService = inject(AdminUserService);
  private readonly dialog = inject(MatDialog);
  private readonly translate = inject(TranslateService, { optional: true });

  readonly user = signal<AdminUser>({
    id: 0,
    nom: '',
    prenom: '',
    email: '',
    telephone: '',
    roles: [],
    active: true,
    deleted: false,
    createdAt: '',
    documents: [],
    documentStatusSummary: 'NONE',
  });
  readonly selectedTabIndex = signal(0);
  readonly auditLogs = signal<AuditLogEntry[]>([]);
  readonly loadingAudit = signal(false);
  private auditLoaded = false;
  private hasChanges = false;

  constructor(
    @Optional() public readonly dialogRef?: MatDialogRef<UserDetailModalComponent, UserDetailModalResult>,
    @Optional() @Inject(MAT_DIALOG_DATA) public readonly data?: UserDetailModalData,
  ) {
    setupAdminUsersFallbackTranslations(this.translate);
    if (data?.user) {
      this.user.set(data.user);
    }
    if (typeof data?.initialTab === 'number') {
      this.selectedTabIndex.set(data.initialTab);
    }
  }

  ngOnInit(): void {
    if (this.selectedTabIndex() === 2) {
      this.loadAudit();
    }
  }

  get initials(): string {
    const f = (this.user().prenom || '').trim().charAt(0);
    const l = (this.user().nom || '').trim().charAt(0);
    return `${f}${l}`.toUpperCase() || '?';
  }

  isPdf(doc: AdminUserDocument): boolean {
    return `${doc.path || ''} ${doc.url || ''}`.toLowerCase().includes('.pdf');
  }

  onTabChange(index: number): void {
    this.selectedTabIndex.set(index);
    if (index === 2 && !this.auditLoaded) {
      this.loadAudit();
    }
  }

  openDocumentViewer(doc: AdminUserDocument): void {
    const ref = this.dialog.open(DocumentViewerComponent, {
      width: '760px',
      maxWidth: '95vw',
      data: {
        user: this.user(),
        documents: this.user().documents,
        selectedDocumentId: doc.id,
      },
    });
    ref.afterClosed().subscribe((result?: DocumentViewerResult) => {
      if (result?.updated) {
        this.hasChanges = true;
        this.user.update((u) => ({ ...u, documents: result.documents }));
        this.auditLoaded = false;
        if (this.selectedTabIndex() === 2) {
          this.loadAudit();
        }
      }
    });
  }

  triggerAction(action: 'editRoles' | 'toggleStatus' | 'delete'): void {
    this.dialogRef?.close({ updated: this.hasChanges, action });
  }

  close(): void {
    this.dialogRef?.close({ updated: this.hasChanges });
  }

  private loadAudit(): void {
    const id = this.user().id;
    if (!id) return;
    this.loadingAudit.set(true);
    this.adminUserService.getUserAuditHistory(id).subscribe({
      next: (logs) => {
        this.auditLogs.set(logs ?? []);
        this.loadingAudit.set(false);
        this.auditLoaded = true;
      },
      error: () => {
        this.auditLogs.set([]);
        this.loadingAudit.set(false);
      },
    });
  }
}
