import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { ProfileComponent } from './profile.component';
import { UserService } from './services/user.service';
import { OcrService } from './services/ocr.service';
import { AuthService } from '../../core/auth/auth.service';
import { User } from './models/user.model';
import { OcrAnalyzeResponse } from './models/ocr.model';

describe('ProfileComponent', () => {
  let component: ProfileComponent;
  let fixture: ComponentFixture<ProfileComponent>;
  let userServiceSpy: jasmine.SpyObj<UserService>;
  let ocrServiceSpy: jasmine.SpyObj<OcrService>;
  let authServiceSpy: jasmine.SpyObj<AuthService>;
  let snackBarSpy: jasmine.Spy;

  const mockUser: User = {
    id: 1,
    firstName: 'Ahmed',
    lastName: 'Benali',
    email: 'ahmed.benali@example.com',
    phone: '0612345678',
    role: 'CLIENT',
    createdAt: '2026-01-15T10:00:00',
    preferenceNotification: 'SMS',
    notificationOptIn: true,
    preferredLanguage: 'FR',
    documents: [
      {
        id: 10,
        type: 'permis',
        status: 'validated',
        url: 'http://minio/permis.pdf',
        uploadedAt: '2026-01-16T10:00:00',
      },
      {
        id: 11,
        type: 'cin',
        status: 'pending',
        url: 'http://minio/cin.pdf',
        uploadedAt: '2026-01-16T11:00:00',
      },
    ],
  };

  const mockOcrResponse: OcrAnalyzeResponse = {
    id: 50,
    documentId: 12,
    documentType: 'PERMIS',
    champs: {
      nom: 'Benali',
      prenom: 'Ahmed',
      numeroPermis: '12/345678',
      categories: ['B'],
      dateDelivrance: '2021-01-15',
      dateExpiration: '2031-01-15',
    },
    confiance: 0.92,
    texteBrut: 'PERMIS DE CONDUIRE\n12/345678',
    verificationManuelleRequise: false,
    statutValidation: 'AUTO_VERIFIED',
    validationCroisee: { valide: true, correspondanceNom: true, correspondancePrenom: true, ecarts: [] },
    alertesFraude: [],
  };

  beforeEach(async () => {
    userServiceSpy = jasmine.createSpyObj('UserService', [
      'getProfile',
      'updateProfile',
      'uploadDocument',
      'deleteDocument',
    ]);
    ocrServiceSpy = jasmine.createSpyObj('OcrService', ['analyze', 'analyzeDocument']);
    authServiceSpy = jasmine.createSpyObj('AuthService', ['logout']);

    userServiceSpy.getProfile.and.returnValue(of(mockUser));
    userServiceSpy.updateProfile.and.returnValue(
      of({ ...mockUser, firstName: 'Karim', phone: '0698765432' }),
    );
    userServiceSpy.uploadDocument.and.returnValue(
      of({
        id: 12,
        type: 'permis',
        status: 'pending',
        url: 'http://minio/new-permis.pdf',
        uploadedAt: '2026-01-17T12:00:00',
      }),
    );
    userServiceSpy.deleteDocument.and.returnValue(of(undefined));
    ocrServiceSpy.analyze.and.returnValue(of(mockOcrResponse));

    await TestBed.configureTestingModule({
      imports: [ProfileComponent, TranslateModule.forRoot()],
      providers: [
        provideNoopAnimations(),
        provideRouter([]),
        { provide: UserService, useValue: userServiceSpy },
        { provide: OcrService, useValue: ocrServiceSpy },
        { provide: AuthService, useValue: authServiceSpy },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(ProfileComponent);
    component = fixture.componentInstance;
    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('fr', {
      OCR: {
        MANUAL_VERIFICATION_REQUIRED: 'Vérification manuelle nécessaire',
      },
    });
    translate.use('fr');
    snackBarSpy = spyOn((component as unknown as { snackBar: { open: jasmine.Spy } }).snackBar, 'open').and.stub();
    fixture.detectChanges();
  });

  it('should load and display user profile on init', () => {
    expect(userServiceSpy.getProfile).toHaveBeenCalled();
    expect(component.user()).toEqual(mockUser);

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('Benali');
    expect(compiled.textContent).toContain('Ahmed');
    expect(compiled.textContent).toContain('ahmed.benali@example.com');
    expect(compiled.textContent).toContain('0612345678');
    expect(compiled.textContent).toContain('CLIENT');
  });

  it('should initialize the form with user profile values', () => {
    expect(component.form.value).toEqual({
      lastName: 'Benali',
      firstName: 'Ahmed',
      phone: '0612345678',
      preferenceNotification: 'SMS',
      notificationOptIn: true,
      preferredLanguage: 'FR',
    });
  });

  it('should validate Moroccan phone format', () => {
    const phoneControl = component.form.controls.phone;
    phoneControl.setValue('12345');
    expect(phoneControl.invalid).toBeTrue();

    phoneControl.setValue('0612345678');
    expect(phoneControl.valid).toBeTrue();

    phoneControl.setValue('+212612345678');
    expect(phoneControl.valid).toBeTrue();
  });

  it('should submit form and show success toast on update', () => {
    component.form.setValue({
      lastName: 'Benali',
      firstName: 'Karim',
      phone: '0698765432',
      preferenceNotification: 'SMS',
      notificationOptIn: true,
      preferredLanguage: 'FR',
    });

    component.save();

    expect(userServiceSpy.updateProfile).toHaveBeenCalledWith({
      lastName: 'Benali',
      firstName: 'Karim',
      phone: '0698765432',
      preferenceNotification: 'SMS',
      notificationOptIn: true,
      preferredLanguage: 'FR',
    });
    expect(snackBarSpy).toHaveBeenCalledWith('Profil mis à jour.', 'OK', { duration: 4000 });
  });

  it('should show error toast on update failure', () => {
    userServiceSpy.updateProfile.and.returnValue(
      throwError(() => ({ error: { message: 'Numéro de téléphone déjà utilisé' } })),
    );

    component.save();

    expect(snackBarSpy).toHaveBeenCalledWith(
      'Numéro de téléphone déjà utilisé',
      'OK',
      { duration: 4000 },
    );
  });

  it('should display status badge with correct labels', () => {
    expect(component.statusLabel('pending')).toBe('En attente');
    expect(component.statusLabel('validated')).toBe('Validé');
    expect(component.statusLabel('rejected')).toBe('Rejeté');

    expect(component.statusTone('pending')).toBe('warning');
    expect(component.statusTone('validated')).toBe('success');
    expect(component.statusTone('rejected')).toBe('error');
  });

  it('should upload document, trigger OCR analysis automatically and display extracted fields', () => {
    const file = new File(['content'], 'permis.pdf', { type: 'application/pdf' });
    const event = {
      target: { files: [file], value: 'fake' },
    } as unknown as Event;

    component.onFileSelected(event, 'permis');
    fixture.detectChanges();

    expect(userServiceSpy.uploadDocument).toHaveBeenCalledWith('permis', file);
    expect(ocrServiceSpy.analyze).toHaveBeenCalledWith(file, jasmine.objectContaining({ documentId: 12, type: 'PERMIS' }));

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('[data-cy="ocr-result-card"]')).toBeTruthy();
    expect(compiled.querySelector('[data-cy="ocr-confidence-chip"]')?.textContent).toContain('92%');
    const permisInput = compiled.querySelector('[data-cy="ocr-field-numeroPermis"]') as HTMLInputElement;
    expect(permisInput?.value).toBe('12/345678');
  });

  it('should save manual OCR corrections when confirming information', () => {
    component.onOcrConfirmed({
      documentType: 'CIN',
      ocrResultId: 50,
      champs: { nom: 'El Amrani', prenom: 'Youssef', numeroCin: 'AB654321' },
    });

    expect(userServiceSpy.updateProfile).toHaveBeenCalledWith({
      lastName: 'El Amrani',
      firstName: 'Youssef',
      phone: '0612345678',
      preferenceNotification: 'SMS',
      notificationOptIn: true,
      preferredLanguage: 'FR',
    });
    expect(snackBarSpy).toHaveBeenCalledWith(
      'Informations confirmées et enregistrées.',
      'OK',
      { duration: 4000 },
    );
  });

  it('should display manual verification warning on low OCR confidence', () => {
    ocrServiceSpy.analyze.and.returnValue(
      of({
        ...mockOcrResponse,
        confiance: 0.48,
        verificationManuelleRequise: true,
        statutValidation: 'MANUAL_REVIEW_REQUIRED',
      }),
    );

    const file = new File(['blurry'], 'permis.jpg', { type: 'image/jpeg' });
    const event = {
      target: { files: [file], value: 'fake' },
    } as unknown as Event;

    component.onFileSelected(event, 'permis');
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('[data-cy="ocr-manual-warning"]')?.textContent).toContain(
      'Vérification manuelle nécessaire',
    );
  });

  it('should reject file upload when size exceeds 5 Mo', () => {
    const bigFile = new File([''], 'big.pdf', { type: 'application/pdf' });
    Object.defineProperty(bigFile, 'size', { value: 6 * 1024 * 1024 });

    const event = {
      target: { files: [bigFile], value: 'fake' },
    } as unknown as Event;

    component.onFileSelected(event, 'permis');
    fixture.detectChanges();

    expect(userServiceSpy.uploadDocument).not.toHaveBeenCalled();
  });

  it('should call authService.logout on logout button click', () => {
    component.logout();
    expect(authServiceSpy.logout).toHaveBeenCalled();
  });
});
