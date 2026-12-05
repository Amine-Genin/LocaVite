import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, filter, map, of, switchMap, take, takeUntil, throwError, timer } from 'rxjs';
import { OcrAnalyzeOptions, OcrAnalyzeResponse } from '../models/ocr.model';

const OCR_API_URL = '/api/ocr/analyze';
const POLL_INTERVAL_MS = 2000;
const MAX_POLL_DURATION_MS = 30000;

@Injectable({ providedIn: 'root' })
export class OcrService {
  private readonly http = inject(HttpClient);

  /**
   * Envoie un fichier document vers `/api/ocr/analyze` via `FormData`
   * et bascule automatiquement en polling (max 30s) si l'analyse est asynchrone.
   */
  analyze(file: File, options?: OcrAnalyzeOptions): Observable<OcrAnalyzeResponse> {
    const formData = new FormData();
    formData.append('file', file);
    if (options?.documentId !== undefined) {
      formData.append('documentId', String(options.documentId));
    }
    if (options?.type) {
      formData.append('type', options.type);
    }
    if (options?.nom) {
      formData.append('nom', options.nom);
    }
    if (options?.prenom) {
      formData.append('prenom', options.prenom);
    }
    if (options?.numeroDocument) {
      formData.append('numeroDocument', options.numeroDocument);
    }

    return this.http.post<OcrAnalyzeResponse>(OCR_API_URL, formData).pipe(
      switchMap((response) => this.resolveOrPoll(response)),
    );
  }

  /**
   * Lance une analyse OCR à partir d'un document déjà persisté (`documentId`).
   */
  analyzeDocument(documentId: number, options?: Omit<OcrAnalyzeOptions, 'documentId'>): Observable<OcrAnalyzeResponse> {
    return this.http
      .post<OcrAnalyzeResponse>(OCR_API_URL, { documentId, ...options })
      .pipe(switchMap((response) => this.resolveOrPoll(response)));
  }

  private resolveOrPoll(initial: OcrAnalyzeResponse): Observable<OcrAnalyzeResponse> {
    const asyncPending =
      initial.status === 'PENDING' ||
      initial.status === 'PROCESSING' ||
      initial.statutValidation === 'PENDING' ||
      initial.statutValidation === 'PROCESSING';

    if (!asyncPending) {
      return of(initial);
    }

    const pollUrl = initial.statusUrl || `/api/ocr/results/${initial.id}`;
    return timer(POLL_INTERVAL_MS, POLL_INTERVAL_MS).pipe(
      takeUntil(timer(MAX_POLL_DURATION_MS)),
      switchMap(() => this.http.get<OcrAnalyzeResponse>(pollUrl)),
      filter(
        (res) =>
          res.status !== 'PENDING' &&
          res.status !== 'PROCESSING' &&
          res.statutValidation !== 'PENDING' &&
          res.statutValidation !== 'PROCESSING',
      ),
      take(1),
      switchMap((res) => {
        if (res.status === 'FAILED') {
          return throwError(() => ({
            error: { message: res.errorMessage || "Échec de l'analyse OCR asynchrone." },
          }));
        }
        return of(res);
      }),
      map((res) => res),
    );
  }
}
