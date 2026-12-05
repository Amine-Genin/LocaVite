export type OcrDocumentType = 'CIN' | 'PERMIS' | 'PASSEPORT';

export type OcrValidationStatus =
  | 'AUTO_VERIFIED'
  | 'MANUAL_REVIEW_REQUIRED'
  | 'FRAUD_SUSPECTED'
  | 'PENDING'
  | 'PROCESSING';

export interface OcrCrossValidationResult {
  valide: boolean;
  correspondanceNom: boolean | null;
  correspondancePrenom: boolean | null;
  ecarts: string[];
}

export interface OcrAnalyzeResponse {
  id: number;
  documentId: number | null;
  documentType: OcrDocumentType;
  champs: Record<string, unknown>;
  confiance: number;
  texteBrut: string;
  verificationManuelleRequise: boolean;
  statutValidation: OcrValidationStatus;
  validationCroisee?: OcrCrossValidationResult;
  alertesFraude?: string[];
  createdAt?: string;
  /** Champs optionnels si le backend répond en mode asynchrone. */
  status?: 'PENDING' | 'PROCESSING' | 'COMPLETED' | 'FAILED';
  statusUrl?: string;
  errorMessage?: string;
}

export interface OcrAnalyzeOptions {
  documentId?: number;
  type?: OcrDocumentType;
  nom?: string;
  prenom?: string;
  numeroDocument?: string;
}

export interface OcrConfirmPayload {
  documentType: OcrDocumentType;
  champs: Record<string, unknown>;
  ocrResultId?: number;
}
