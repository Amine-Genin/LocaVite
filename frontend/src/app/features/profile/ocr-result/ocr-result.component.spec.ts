import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { TranslateModule } from '@ngx-translate/core';
import { OcrResultComponent } from './ocr-result.component';
import { OcrAnalyzeResponse } from '../models/ocr.model';

describe('OcrResultComponent', () => {
  let component: OcrResultComponent;
  let fixture: ComponentFixture<OcrResultComponent>;

  const sampleCinResult: OcrAnalyzeResponse = {
    id: 1,
    documentId: 10,
    documentType: 'CIN',
    champs: {
      nom: 'BENALI',
      prenom: 'Ahmed',
      numeroCin: 'AB123456',
      dateNaissance: '1992-05-15',
      lieuNaissance: 'Casablanca',
      dateExpiration: '2032-08-20',
    },
    confiance: 0.94,
    texteBrut: 'ROYAUME DU MAROC\nCARTE NATIONALE\nAB123456',
    verificationManuelleRequise: false,
    statutValidation: 'AUTO_VERIFIED',
    validationCroisee: { valide: true, correspondanceNom: true, correspondancePrenom: true, ecarts: [] },
    alertesFraude: [],
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [OcrResultComponent, TranslateModule.forRoot()],
      providers: [provideNoopAnimations()],
    }).compileComponents();

    fixture = TestBed.createComponent(OcrResultComponent);
    component = fixture.componentInstance;
  });

  it('should display analyzing spinner and message', () => {
    component.analyzing = true;
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[data-cy="ocr-analyzing"]')).toBeTruthy();
  });

  it('should display extracted CIN fields, high confidence badge and confirmed comparison', () => {
    component.result = sampleCinResult;
    component.profileLastName = 'Benali';
    component.profileFirstName = 'Ahmed';
    component.ngOnChanges({ result: { currentValue: sampleCinResult, previousValue: null, firstChange: true, isFirstChange: () => true } });
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(component.form.controls['numeroCin'].value).toBe('AB123456');
    expect(component.confidenceLevel).toBe('high');
    expect(el.querySelector('[data-cy="ocr-confidence-chip"]')?.textContent).toContain('94%');
    expect(el.querySelector('[data-cy="ocr-profile-comparison"]')?.textContent).toContain('Informations confirmées');
  });

  it('should flag low confidence (< 0.7) with manual verification warning', () => {
    const lowConfResult: OcrAnalyzeResponse = {
      ...sampleCinResult,
      confiance: 0.52,
      verificationManuelleRequise: true,
      statutValidation: 'MANUAL_REVIEW_REQUIRED',
    };
    component.result = lowConfResult;
    component.ngOnChanges({ result: { currentValue: lowConfResult, previousValue: null, firstChange: true, isFirstChange: () => true } });
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(component.confidenceLevel).toBe('low');
    expect(el.querySelector('[data-cy="ocr-manual-warning"]')).toBeTruthy();
  });

  it('should detect profile mismatch and emit manually corrected fields on confirm', () => {
    component.result = sampleCinResult;
    component.profileLastName = 'Alami';
    component.profileFirstName = 'Ahmed';
    component.ngOnChanges({ result: { currentValue: sampleCinResult, previousValue: null, firstChange: true, isFirstChange: () => true } });
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[data-cy="ocr-profile-comparison"]')?.textContent).toContain('Veuillez vérifier');

    const emitSpy = spyOn(component.confirmed, 'emit');
    component.form.controls['nom'].setValue('Alami');
    component.form.controls['numeroCin'].setValue('AB999999');
    component.onConfirm();

    expect(emitSpy).toHaveBeenCalledWith(
      jasmine.objectContaining({
        documentType: 'CIN',
        ocrResultId: 1,
        champs: jasmine.objectContaining({ nom: 'Alami', numeroCin: 'AB999999' }),
      }),
    );
  });
});
