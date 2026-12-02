import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { TranslateModule } from '@ngx-translate/core';
import { of } from 'rxjs';

import { DocumentViewerComponent } from './document-viewer.component';
import { AdminUserService } from '../services/admin-user.service';
import { AdminUserDocument } from '../models/admin-user.model';

describe('DocumentViewerComponent', () => {
  let component: DocumentViewerComponent;
  let fixture: ComponentFixture<DocumentViewerComponent>;
  let adminUserServiceSpy: jasmine.SpyObj<AdminUserService>;
  let dialogRefSpy: jasmine.SpyObj<MatDialogRef<DocumentViewerComponent>>;
  let snackBarSpy: jasmine.SpyObj<MatSnackBar>;

  const mockDocs: AdminUserDocument[] = [
    {
      id: 10,
      userId: 2,
      type: 'PERMIS',
      path: '2/PERMIS/permis.pdf',
      status: 'PENDING',
      url: 'http://localhost:9000/docs/permis.pdf',
      uploadedAt: '2026-02-16T09:00:00',
    },
    {
      id: 11,
      userId: 2,
      type: 'CIN',
      path: '2/CIN/cin.jpg',
      status: 'PENDING',
      url: 'http://localhost:9000/docs/cin.jpg',
      uploadedAt: '2026-02-16T09:05:00',
    },
  ];

  beforeEach(async () => {
    adminUserServiceSpy = jasmine.createSpyObj('AdminUserService', ['verifyDocument']);
    dialogRefSpy = jasmine.createSpyObj('MatDialogRef', ['close']);
    snackBarSpy = jasmine.createSpyObj('MatSnackBar', ['open']);

    adminUserServiceSpy.verifyDocument.and.callFake((id, status) =>
      of({ ...mockDocs[0], id, status }),
    );

    await TestBed.configureTestingModule({
      imports: [DocumentViewerComponent, NoopAnimationsModule, TranslateModule.forRoot()],
      providers: [
        { provide: AdminUserService, useValue: adminUserServiceSpy },
        { provide: MatDialogRef, useValue: dialogRefSpy },
        { provide: MatSnackBar, useValue: snackBarSpy },
        {
          provide: MAT_DIALOG_DATA,
          useValue: {
            documents: mockDocs,
            user: {
              id: 2,
              nom: 'Alaoui',
              prenom: 'Fatima',
              email: 'fatima@locavite.ma',
              telephone: '+212611223344',
              roles: ['CLIENT'],
              active: true,
              deleted: false,
              createdAt: '2026-02-15T12:00:00',
              documents: mockDocs,
              documentStatusSummary: 'PENDING',
            },
          },
        },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(DocumentViewerComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should offer a safe PDF link and render an image preview when an image is selected', () => {
    expect(component.activeDocument()?.id).toBe(10);
    expect(component.isPdf(mockDocs[0])).toBeTrue();
    expect(fixture.nativeElement.querySelector('[data-testid="pdf-preview-link"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('[data-cy="btn-open-doc-external"]')).toBeTruthy();

    component.selectDocument(mockDocs[1]);
    fixture.detectChanges();
    expect(component.isPdf(mockDocs[1])).toBeFalse();
    expect(fixture.nativeElement.querySelector('[data-testid="doc-image-preview"]')).toBeTruthy();
  });

  it('should verify document as VALIDATED and mark changes on close', () => {
    component.verify('VALIDATED');

    expect(adminUserServiceSpy.verifyDocument).toHaveBeenCalledWith(10, 'VALIDATED');
    expect(component.activeDocument()?.status).toBe('VALIDATED');
    expect(snackBarSpy.open).toHaveBeenCalled();

    component.close();
    expect(dialogRefSpy.close).toHaveBeenCalledWith(
      jasmine.objectContaining({ updated: true }),
    );
  });

  it('should reject document as REJECTED', () => {
    component.verify('REJECTED');

    expect(adminUserServiceSpy.verifyDocument).toHaveBeenCalledWith(10, 'REJECTED');
    expect(component.activeDocument()?.status).toBe('REJECTED');
  });
});
