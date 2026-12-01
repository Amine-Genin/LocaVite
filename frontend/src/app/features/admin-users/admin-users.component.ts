import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { MatCardModule } from '@angular/material/card';
import { MatTableModule } from '@angular/material/table';
import { MatTabsModule } from '@angular/material/tabs';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatChipsModule } from '@angular/material/chips';
import { MatBadgeModule } from '@angular/material/badge';
import { MatMenuModule } from '@angular/material/menu';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { Subject, debounceTime, distinctUntilChanged, takeUntil } from 'rxjs';

import {
  AdminRole,
  AdminUser,
  AdminUserFilterParams,
  AdminUserStats,
  DocumentStatusSummary,
} from './models/admin-user.model';
import { AdminUserService } from './services/admin-user.service';
import { AuthService } from '../../core/auth/auth.service';
import {
  RoleChangeModalComponent,
  RoleChangeModalResult,
} from './role-change-modal/role-change-modal.component';
import {
  DocumentViewerComponent,
  DocumentViewerResult,
} from './document-viewer/document-viewer.component';
import {
  UserDetailModalComponent,
  UserDetailModalResult,
} from './user-detail-modal/user-detail-modal.component';
import { ConfirmDeleteModalComponent } from './confirm-delete-modal/confirm-delete-modal.component';
import { setupAdminUsersFallbackTranslations } from './admin-users.constants';

const TAB_ROLE_MAP: (AdminRole | '')[] = ['', 'CLIENT', 'AGENCE', 'ADMIN'];

@Component({
  selector: 'app-admin-users',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    MatCardModule,
    MatTableModule,
    MatTabsModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatButtonModule,
    MatIconModule,
    MatChipsModule,
    MatBadgeModule,
    MatMenuModule,
    MatTooltipModule,
    MatPaginatorModule,
    MatProgressSpinnerModule,
    MatDialogModule,
    TranslateModule,
  ],
  templateUrl: './admin-users.component.html',
  styleUrl: './admin-users.component.scss',
})
export class AdminUsersComponent implements OnInit, OnDestroy {
  private readonly adminUserService = inject(AdminUserService);
  private readonly authService = inject(AuthService);
  private readonly dialog = inject(MatDialog);
  private readonly snackBar = inject(MatSnackBar);
  private readonly fb = inject(FormBuilder);
  private readonly translate = inject(TranslateService, { optional: true });
  private readonly destroy$ = new Subject<void>();

  readonly displayedColumns: string[] = [
    'avatar',
    'nom',
    'email',
    'telephone',
    'roles',
    'statut',
    'documents',
    'createdAt',
    'actions',
  ];

  readonly filterForm: FormGroup = this.fb.group({
    search: [''],
    role: [''],
    status: [''],
    documentStatus: [''],
  });

  readonly users = signal<AdminUser[]>([]);
  readonly stats = signal<AdminUserStats>({
    totalUsers: 0,
    activeUsers: 0,
    inactiveUsers: 0,
    clientsCount: 0,
    agencesCount: 0,
    adminsCount: 0,
    pendingVerificationCount: 0,
  });

  readonly selectedTabIndex = signal<number>(0);
  readonly isLoading = signal<boolean>(false);
  readonly errorMessage = signal<string | null>(null);
  readonly pageIndex = signal<number>(0);
  readonly pageSize = signal<number>(10);
  readonly totalElements = signal<number>(0);

  constructor() {
    setupAdminUsersFallbackTranslations(this.translate);
  }

  ngOnInit(): void {
    this.filterForm
      .get('search')
      ?.valueChanges.pipe(debounceTime(300), distinctUntilChanged(), takeUntil(this.destroy$))
      .subscribe(() => {
        this.pageIndex.set(0);
        this.loadUsers();
      });

    this.loadStats();
    this.loadUsers();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  loadUsers(): void {
    this.isLoading.set(true);
    this.errorMessage.set(null);

    const formVal = this.filterForm.value;
    const params: AdminUserFilterParams = {
      page: this.pageIndex(),
      size: this.pageSize(),
      search: (formVal.search || '').trim() || undefined,
      role: (formVal.role as AdminRole | '') || undefined,
      status: (formVal.status as 'ACTIVE' | 'INACTIVE' | '') || undefined,
      documentStatus: (formVal.documentStatus as DocumentStatusSummary | '') || undefined,
      sort: 'createdAt,desc',
    };

    this.adminUserService.getUsers(params).subscribe({
      next: (res) => {
        const content = res?.content ?? [];
        const total = res?.page?.totalElements ?? res?.totalElements ?? content.length;
        this.users.set(content);
        this.totalElements.set(total);
        this.isLoading.set(false);
      },
      error: () => {
        this.users.set([]);
        this.totalElements.set(0);
        this.isLoading.set(false);
        this.errorMessage.set(
          this.t('ADMIN_USERS.MESSAGES.LOAD_ERROR', 'Erreur lors du chargement des utilisateurs.'),
        );
      },
    });
  }

  loadStats(): void {
    this.adminUserService.getStats().subscribe({
      next: (stats) => {
        if (stats) {
          this.stats.set(stats);
        }
      },
      error: () => {
        // Non-blocking stats load
      },
    });
  }

  refreshAll(): void {
    this.loadStats();
    this.loadUsers();
  }

  onTabChange(index: number): void {
    this.selectedTabIndex.set(index);
    const roleForTab = TAB_ROLE_MAP[index] ?? '';
    this.filterForm.patchValue({ role: roleForTab }, { emitEvent: false });
    this.pageIndex.set(0);
    this.loadUsers();
  }

  applyFilters(): void {
    const selectedRole = (this.filterForm.get('role')?.value || '') as AdminRole | '';
    const tabIdx = TAB_ROLE_MAP.indexOf(selectedRole);
    this.selectedTabIndex.set(tabIdx >= 0 ? tabIdx : 0);
    this.pageIndex.set(0);
    this.loadUsers();
  }

  resetFilters(): void {
    this.filterForm.reset(
      { search: '', role: '', status: '', documentStatus: '' },
      { emitEvent: false },
    );
    this.selectedTabIndex.set(0);
    this.pageIndex.set(0);
    this.loadUsers();
  }

  onPageChange(event: PageEvent): void {
    this.pageIndex.set(event.pageIndex);
    this.pageSize.set(event.pageSize);
    this.loadUsers();
  }

  openDetailModal(user: AdminUser, initialTab = 0): void {
    const ref = this.dialog.open(UserDetailModalComponent, {
      width: '680px',
      maxWidth: '95vw',
      data: { user, initialTab },
    });

    ref.afterClosed().subscribe((result?: UserDetailModalResult) => {
      if (result?.updated) {
        this.refreshAll();
      }
      if (result?.action === 'editRoles') {
        this.openRoleModal(user);
      } else if (result?.action === 'toggleStatus') {
        this.toggleUserStatus(user);
      } else if (result?.action === 'delete') {
        this.confirmDelete(user);
      }
    });
  }

  openRoleModal(user: AdminUser): void {
    const ref = this.dialog.open(RoleChangeModalComponent, {
      width: '460px',
      maxWidth: '95vw',
      data: { user },
    });

    ref.afterClosed().subscribe((result?: RoleChangeModalResult) => {
      if (!result?.roles?.length) return;
      this.adminUserService.assignRoles(user.id, result.roles).subscribe({
        next: () => {
          this.snackBar.open(
            this.t('ADMIN_USERS.MESSAGES.ROLES_UPDATED', 'Rôles mis à jour avec succès.'),
            'OK',
            { duration: 3000 },
          );
          this.refreshAll();
        },
        error: (err) => {
          const msg = err?.error?.message || this.t('ADMIN_USERS.MESSAGES.ROLES_ERROR', 'Impossible de modifier les rôles.');
          this.snackBar.open(msg, 'Fermer', { duration: 4000 });
        },
      });
    });
  }

  openDocumentViewer(user: AdminUser): void {
    const ref = this.dialog.open(DocumentViewerComponent, {
      width: '780px',
      maxWidth: '95vw',
      data: { user, documents: user.documents },
    });

    ref.afterClosed().subscribe((result?: DocumentViewerResult) => {
      if (result?.updated) {
        this.refreshAll();
      }
    });
  }

  toggleUserStatus(user: AdminUser): void {
    const nextActive = !user.active;
    this.adminUserService.updateStatus(user.id, nextActive).subscribe({
      next: () => {
        const msgKey = nextActive
          ? 'ADMIN_USERS.MESSAGES.STATUS_ACTIVATED'
          : 'ADMIN_USERS.MESSAGES.STATUS_DEACTIVATED';
        const fallback = nextActive
          ? 'Compte activé avec succès.'
          : 'Compte désactivé avec succès.';
        this.snackBar.open(this.t(msgKey, fallback), 'OK', { duration: 3000 });
        this.refreshAll();
      },
      error: (err) => {
        const msg = err?.error?.message || this.t('ADMIN_USERS.MESSAGES.STATUS_ERROR', 'Impossible de modifier le statut du compte.');
        this.snackBar.open(msg, 'Fermer', { duration: 4000 });
      },
    });
  }

  confirmDelete(user: AdminUser): void {
    const ref = this.dialog.open(ConfirmDeleteModalComponent, {
      width: '440px',
      maxWidth: '95vw',
      data: { user },
    });

    ref.afterClosed().subscribe((confirmed?: boolean) => {
      if (!confirmed) return;
      this.adminUserService.deleteUser(user.id).subscribe({
        next: () => {
          this.snackBar.open(
            this.t('ADMIN_USERS.MESSAGES.DELETED', 'Compte supprimé avec succès.'),
            'OK',
            { duration: 3000 },
          );
          this.refreshAll();
        },
        error: (err) => {
          const msg = err?.error?.message || this.t('ADMIN_USERS.MESSAGES.DELETE_ERROR', 'Impossible de supprimer cet utilisateur.');
          this.snackBar.open(msg, 'Fermer', { duration: 4000 });
        },
      });
    });
  }

  exportCsv(): void {
    const list = this.users();
    if (!list.length) {
      this.snackBar.open(
        this.t('ADMIN_USERS.MESSAGES.EXPORT_EMPTY', 'Aucun utilisateur à exporter.'),
        'OK',
        { duration: 2500 },
      );
      return;
    }

    const headers = ['ID', 'Prénom', 'Nom', 'Email', 'Téléphone', 'Rôles', 'Statut', 'Documents', 'Date inscription'];
    const rows = list.map((u) => [
      u.id,
      this.escapeCsv(u.prenom),
      this.escapeCsv(u.nom),
      this.escapeCsv(u.email),
      this.escapeCsv(u.telephone),
      this.escapeCsv((u.roles || []).join(', ')),
      u.active ? 'ACTIF' : 'INACTIF',
      u.documentStatusSummary,
      u.createdAt || '',
    ]);

    const csvContent =
      'data:text/csv;charset=utf-8,\uFEFF' +
      [headers.join(';'), ...rows.map((r) => r.join(';'))].join('\n');

    const encodedUri = encodeURI(csvContent);
    const link = document.createElement('a');
    link.setAttribute('href', encodedUri);
    link.setAttribute('download', `utilisateurs-export-${new Date().toISOString().slice(0, 10)}.csv`);
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
  }

  getInitials(user: AdminUser): string {
    const f = (user.prenom || '').trim().charAt(0);
    const l = (user.nom || '').trim().charAt(0);
    return `${f}${l}`.toUpperCase() || '?';
  }

  getRoleClass(role: string): string {
    const clean = (role || '').replace(/^ROLE_/, '').toUpperCase();
    switch (clean) {
      case 'ADMIN':
        return 'role-admin';
      case 'AGENCE':
        return 'role-agence';
      default:
        return 'role-client';
    }
  }

  getDocChipClass(summary: DocumentStatusSummary): string {
    switch (summary) {
      case 'VALIDATED':
        return 'chip-success';
      case 'PENDING':
        return 'chip-pending';
      case 'REJECTED':
        return 'chip-failed';
      default:
        return 'chip-neutral';
    }
  }

  getPendingDocsCount(user: AdminUser): number {
    return (user.documents || []).filter((d) => d.status === 'PENDING').length;
  }

  isSelf(user: AdminUser): boolean {
    const currentEmail = this.authService.getCurrentUser()?.email;
    return Boolean(currentEmail && user.email && currentEmail.toLowerCase() === user.email.toLowerCase());
  }

  private escapeCsv(value: string): string {
    const raw = (value || '').replace(/"/g, '""');
    return `"${raw}"`;
  }

  private t(key: string, fallback: string): string {
    if (this.translate) {
      const val = this.translate.instant(key);
      if (val && val !== key) return val;
    }
    return fallback;
  }
}
