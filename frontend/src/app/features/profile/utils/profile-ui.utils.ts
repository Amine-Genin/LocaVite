import { MatSnackBar } from '@angular/material/snack-bar';
import { TranslateService } from '@ngx-translate/core';
import { BadgeTone } from '../../../shared/components/status-badge/status-badge.component';
import { DocumentStatus } from '../models/user.model';

/** Maps a document validation status to a UI badge tone. */
export function documentStatusTone(status: DocumentStatus | string): BadgeTone {
  const key = (status || '').toLowerCase();
  const map: Record<string, BadgeTone> = {
    pending: 'warning',
    validated: 'success',
    rejected: 'error',
  };
  return map[key] || 'info';
}

/** Resolves the localized label for a document validation status. */
export function documentStatusLabel(
  status: DocumentStatus | string,
  translate: TranslateService | null,
): string {
  const key = (status || '').toLowerCase();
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
    return translateWithFallback(translate, labelKeyMap[key], fallbackMap[key]);
  }
  return status;
}

/** Extracts a readable error message from an API error payload. */
export function extractApiErrorMessage(err: unknown, fallback: string): string {
  const errorObj = err as { error?: { errors?: Record<string, string>; message?: string } };
  if (errorObj?.error?.errors && typeof errorObj.error.errors === 'object') {
    const messages = Object.values(errorObj.error.errors).filter(Boolean);
    if (messages.length > 0) {
      return messages.join(', ');
    }
  }
  return errorObj?.error?.message ?? fallback;
}

/** Returns the translated string for a key or falls back when unavailable. */
export function translateWithFallback(
  translate: TranslateService | null,
  key: string,
  fallback: string,
): string {
  if (translate) {
    const val = translate.instant(key);
    if (val && val !== key) {
      return val;
    }
  }
  return fallback;
}

/** Displays a localized profile notification toast via MatSnackBar. */
export function showProfileToast(
  snackBar: MatSnackBar,
  translate: TranslateService | null,
  message: string,
): void {
  const okLabel = translateWithFallback(translate, 'COMMON.OK', 'OK');
  snackBar.open(message, okLabel, { duration: 4000 });
}
