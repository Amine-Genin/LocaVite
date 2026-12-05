import { TestBed, fakeAsync, tick } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { OcrService } from './ocr.service';
import { OcrAnalyzeResponse } from '../models/ocr.model';

describe('OcrService', () => {
  let service: OcrService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(OcrService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should send FormData to /api/ocr/analyze and return synchronous result', () => {
    const file = new File(['cin-bytes'], 'cin.png', { type: 'image/png' });
    const mockResponse: OcrAnalyzeResponse = {
      id: 1,
      documentId: 11,
      documentType: 'CIN',
      champs: { nom: 'BENALI', prenom: 'Ahmed', numeroCin: 'AB123456' },
      confiance: 0.93,
      texteBrut: 'CIN AB123456',
      verificationManuelleRequise: false,
      statutValidation: 'AUTO_VERIFIED',
    };

    let received: OcrAnalyzeResponse | undefined;
    service.analyze(file, { documentId: 11, type: 'CIN', nom: 'Benali', prenom: 'Ahmed' }).subscribe((res) => {
      received = res;
    });

    const req = httpMock.expectOne('/api/ocr/analyze');
    expect(req.request.method).toBe('POST');
    expect(req.request.body instanceof FormData).toBeTrue();
    const formData = req.request.body as FormData;
    expect(formData.get('documentId')).toBe('11');
    expect(formData.get('type')).toBe('CIN');
    req.flush(mockResponse);

    expect(received).toEqual(mockResponse);
  });

  it('should poll statusUrl when initial response is PENDING and emit completed result', fakeAsync(() => {
    const file = new File(['permis'], 'permis.jpg', { type: 'image/jpeg' });
    let received: OcrAnalyzeResponse | undefined;

    service.analyze(file).subscribe((res) => {
      received = res;
    });

    const postReq = httpMock.expectOne('/api/ocr/analyze');
    postReq.flush({
      id: 77,
      documentId: null,
      documentType: 'PERMIS',
      champs: {},
      confiance: 0,
      texteBrut: '',
      verificationManuelleRequise: false,
      statutValidation: 'PENDING',
      status: 'PENDING',
      statusUrl: '/api/ocr/results/77',
    });

    tick(2000);
    const poll1 = httpMock.expectOne('/api/ocr/results/77');
    poll1.flush({
      id: 77,
      documentId: null,
      documentType: 'PERMIS',
      champs: {},
      confiance: 0,
      texteBrut: '',
      verificationManuelleRequise: false,
      statutValidation: 'PROCESSING',
      status: 'PROCESSING',
    });

    tick(2000);
    const poll2 = httpMock.expectOne('/api/ocr/results/77');
    poll2.flush({
      id: 77,
      documentId: null,
      documentType: 'PERMIS',
      champs: { numeroPermis: '12/345678' },
      confiance: 0.9,
      texteBrut: '12/345678',
      verificationManuelleRequise: false,
      statutValidation: 'AUTO_VERIFIED',
      status: 'COMPLETED',
    });

    expect(received?.champs['numeroPermis']).toBe('12/345678');
  }));
});
