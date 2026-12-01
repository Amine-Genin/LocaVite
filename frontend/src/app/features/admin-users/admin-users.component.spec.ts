import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';

import { AdminUsersComponent } from './admin-users.component';
import { AdminUserService } from './services/admin-user.service';
import { AuthService } from '../../core/auth/auth.service';
import { AdminUser, AdminUserPageResponse, AdminUserStats } from './models/admin-user.model';

describe('AdminUsersComponent', () => {
  let component: AdminUsersComponent;
  let fixture: ComponentFixture<AdminUsersComponent>;
  let adminUserServiceSpy: jasmine.SpyObj<AdminUserService>;
  let authServiceSpy: jasmine.SpyObj<AuthService>;
  let dialogSpy: jasmine.SpyObj<MatDialog>;
  let snackBarSpy: jasmine.SpyObj<MatSnackBar>;

  const mockUsers: AdminUser[] = [
    {
      id: 1,
      nom: 'System',
      prenom: 'Admin',
      email: 'admin@locavite.ma',
      telephone: '+212600000001',
      roles: ['ADMIN'],
      active: true,
      deleted: false,
      createdAt: '2026-01-10T10:00:00',
      documents: [],
      documentStatusSummary: 'NONE',
    },
    {
      id: 2,
      nom: 'Alaoui',
      prenom: 'Fatima',
      email: 'fatima@locavite.ma',
      telephone: '+212611223344',
      roles: ['CLIENT'],
      active: true,
      deleted: false,
      createdAt: '2026-02-15T12:00:00',
      documents: [
        {
          id: 10,
          userId: 2,
          type: 'PERMIS',
          status: 'PENDING',
          url: 'http://localhost:9000/docs/permis.pdf',
          uploadedAt: '2026-02-16T09:00:00',
        },
      ],
      documentStatusSummary: 'PENDING',
    },
    {
      id: 3,
      nom: 'Atlas Cars',
      prenom: 'Agence',
      email: 'agence@locavite.ma',
      telephone: '+212622334455',
      roles: ['AGENCE'],
      active: false,
      deleted: false,
      createdAt: '2026-03-01T08:30:00',
      documents: [],
      documentStatusSummary: 'NONE',
    },
  ];

  const mockPage: AdminUserPageResponse = {
    content: mockUsers,
    totalElements: 3,
    totalPages: 1,
    size: 10,
    number: 0,
  };

  const mockStats: AdminUserStats = {
    totalUsers: 3,
    activeUsers: 2,
    inactiveUsers: 1,
    clientsCount: 1,
    agencesCount: 1,
    adminsCount: 1,
    pendingVerificationCount: 1,
  };

  beforeEach(async () => {
    adminUserServiceSpy = jasmine.createSpyObj('AdminUserService', [
      'getUsers',
      'getStats',
      'assignRoles',
      'updateStatus',
      'deleteUser',
      'verifyDocument',
      'getUserAuditHistory',
    ]);
    authServiceSpy = jasmine.createSpyObj('AuthService', ['getCurrentUser']);
    const mockDialogRef = {
      afterClosed: () => of(null),
      close: jasmine.createSpy('close'),
    };
    dialogSpy = jasmine.createSpyObj('MatDialog', {
      open: mockDialogRef,
    });
    snackBarSpy = jasmine.createSpyObj('MatSnackBar', ['open']);

    adminUserServiceSpy.getUsers.and.returnValue(of(mockPage));
    adminUserServiceSpy.getStats.and.returnValue(of(mockStats));
    adminUserServiceSpy.assignRoles.and.returnValue(of({ ...mockUsers[1], roles: ['CLIENT', 'AGENCE'] }));
    adminUserServiceSpy.updateStatus.and.returnValue(of({ ...mockUsers[1], active: false }));
    adminUserServiceSpy.deleteUser.and.returnValue(of(void 0));
    authServiceSpy.getCurrentUser.and.returnValue({
      id: 1,
      nom: 'System',
      prenom: 'Admin',
      email: 'admin@locavite.ma',
      telephone: '+212600000001',
      roles: ['ADMIN'],
      createdAt: '2026-01-10T10:00:00',
    });

    await TestBed.configureTestingModule({
      imports: [AdminUsersComponent, NoopAnimationsModule, TranslateModule.forRoot()],
      providers: [
        { provide: AdminUserService, useValue: adminUserServiceSpy },
        { provide: AuthService, useValue: authServiceSpy },
        { provide: MatDialog, useValue: dialogSpy },
        { provide: MatSnackBar, useValue: snackBarSpy },
      ],
    })
      .overrideComponent(AdminUsersComponent, {
        set: {
          providers: [
            { provide: MatDialog, useValue: dialogSpy },
            { provide: MatSnackBar, useValue: snackBarSpy },
          ],
        },
      })
      .compileComponents();

    fixture = TestBed.createComponent(AdminUsersComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should display users in the table and load stats on init', () => {
    expect(component).toBeTruthy();
    expect(adminUserServiceSpy.getUsers).toHaveBeenCalled();
    expect(adminUserServiceSpy.getStats).toHaveBeenCalled();
    expect(component.users().length).toBe(3);

    const rows = fixture.nativeElement.querySelectorAll('tr.mat-mdc-row');
    expect(rows.length).toBe(3);
    expect(fixture.nativeElement.textContent).toContain('fatima@locavite.ma');
    expect(fixture.nativeElement.textContent).toContain('agence@locavite.ma');
  });

  it('should update roles via RoleChangeModal and refresh users list and stats', () => {
    dialogSpy.open.and.returnValue({
      afterClosed: () => of({ roles: ['CLIENT', 'AGENCE'] }),
    } as unknown as ReturnType<typeof dialogSpy.open>);

    const initialGetUsersCalls = adminUserServiceSpy.getUsers.calls.count();
    const initialGetStatsCalls = adminUserServiceSpy.getStats.calls.count();

    component.openRoleModal(mockUsers[1]);

    expect(dialogSpy.open).toHaveBeenCalled();
    expect(adminUserServiceSpy.assignRoles).toHaveBeenCalledWith(2, ['CLIENT', 'AGENCE']);
    expect(adminUserServiceSpy.getUsers.calls.count()).toBe(initialGetUsersCalls + 1);
    expect(adminUserServiceSpy.getStats.calls.count()).toBe(initialGetStatsCalls + 1);
    expect(snackBarSpy.open).toHaveBeenCalled();
  });

  it('should refresh users when DocumentViewer verifies a document', () => {
    dialogSpy.open.and.returnValue({
      afterClosed: () => of({ updated: true, documents: [] }),
    } as unknown as ReturnType<typeof dialogSpy.open>);

    const initialGetUsersCalls = adminUserServiceSpy.getUsers.calls.count();
    component.openDocumentViewer(mockUsers[1]);

    expect(dialogSpy.open).toHaveBeenCalled();
    expect(adminUserServiceSpy.getUsers.calls.count()).toBe(initialGetUsersCalls + 1);
  });

  it('should filter by role tab and reset page index', () => {
    component.pageIndex.set(2);
    component.onTabChange(1);

    expect(component.pageIndex()).toBe(0);
    expect(adminUserServiceSpy.getUsers).toHaveBeenCalledWith(
      jasmine.objectContaining({ role: 'CLIENT', page: 0 }),
    );
  });

  it('should search with debounce', fakeAsync(() => {
    const initialCalls = adminUserServiceSpy.getUsers.calls.count();
    component.filterForm.patchValue({ search: 'Fatima' });
    tick(350);

    expect(adminUserServiceSpy.getUsers.calls.count()).toBe(initialCalls + 1);
    expect(adminUserServiceSpy.getUsers).toHaveBeenCalledWith(
      jasmine.objectContaining({ search: 'Fatima' }),
    );
  }));

  it('should toggle user active status and refresh', () => {
    component.toggleUserStatus(mockUsers[1]);
    expect(adminUserServiceSpy.updateStatus).toHaveBeenCalledWith(2, false);
    expect(snackBarSpy.open).toHaveBeenCalled();
  });

  it('should soft delete user after confirmation modal', () => {
    dialogSpy.open.and.returnValue({
      afterClosed: () => of(true),
    } as unknown as ReturnType<typeof dialogSpy.open>);

    component.confirmDelete(mockUsers[1]);

    expect(adminUserServiceSpy.deleteUser).toHaveBeenCalledWith(2);
    expect(snackBarSpy.open).toHaveBeenCalled();
  });

  it('should export CSV when users exist', () => {
    const createElSpy = spyOn(document, 'createElement').and.callThrough();
    component.exportCsv();
    expect(createElSpy).toHaveBeenCalledWith('a');
  });

  it('should handle error when loading users fails', () => {
    adminUserServiceSpy.getUsers.and.returnValue(throwError(() => new Error('Network error')));
    component.loadUsers();
    expect(component.isLoading()).toBeFalse();
    expect(component.errorMessage()).toBeTruthy();
  });
});
