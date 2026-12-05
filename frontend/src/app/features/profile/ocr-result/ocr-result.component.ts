import { CommonModule } from '@angular/common';
import { Component, Input, OnChanges, Output, EventEmitter, SimpleChanges, computed, inject, signal } from '@angular/core';
import { FormBuilder, FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatChipsModule } from '@angular/material/chips';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { TranslateModule } from '@ngx-translate/core';
import { OcrAnalyzeResponse, OcrConfirmPayload, OcrDocumentType } from '../models/ocr.model';

export interface OcrFieldDef {
  key: string;
  labelKey: string;
  fallbackLabel: string;
}

const FIELDS_BY_TYPE: Record<OcrDocumentType, OcrFieldDef[]> = {
  CIN: [
    { key: 'nom', labelKey: 'OCR.FIELD_NOM', fallbackLabel: 'Nom' },
    { key: 'prenom', labelKey: 'OCR.FIELD_PRENOM', fallbackLabel: 'Prénom' },
    { key: 'numeroCin', labelKey: 'OCR.FIELD_NUMERO_CIN', fallbackLabel: 'Numéro CIN' },
    { key: 'dateNaissance', labelKey: 'OCR.FIELD_DATE_NAISSANCE', fallbackLabel: 'Date de naissance' },
    { key: 'lieuNaissance', labelKey: 'OCR.FIELD_LIEU_NAISSANCE', fallbackLabel: 'Lieu de naissance' },
    { key: 'dateExpiration', labelKey: 'OCR.FIELD_DATE_EXPIRATION', fallbackLabel: "Date d'expiration" },
  ],
  PERMIS: [
    { key: 'nom', labelKey: 'OCR.FIELD_NOM', fallbackLabel: 'Nom' },
    { key: 'prenom', labelKey: 'OCR.FIELD_PRENOM', fallbackLabel: 'Prénom' },
    { key: 'numeroPermis', labelKey: 'OCR.FIELD_NUMERO_PERMIS', fallbackLabel: 'Numéro de permis' },
    { key: 'categories', labelKey: 'OCR.FIELD_CATEGORIES', fallbackLabel: 'Catégories' },
    { key: 'dateDelivrance', labelKey: 'OCR.FIELD_DATE_DELIVRANCE', fallbackLabel: 'Date de délivrance' },
    { key: 'dateExpiration', labelKey: 'OCR.FIELD_DATE_EXPIRATION', fallbackLabel: "Date d'expiration" },
  ],
  PASSEPORT: [
    { key: 'nom', labelKey: 'OCR.FIELD_NOM', fallbackLabel: 'Nom' },
    { key: 'prenom', labelKey: 'OCR.FIELD_PRENOM', fallbackLabel: 'Prénom' },
    { key: 'numeroPasseport', labelKey: 'OCR.FIELD_NUMERO_PASSEPORT', fallbackLabel: 'Numéro de passeport' },
    { key: 'nationalite', labelKey: 'OCR.FIELD_NATIONALITE', fallbackLabel: 'Nationalité' },
    { key: 'dateNaissance', labelKey: 'OCR.FIELD_DATE_NAISSANCE', fallbackLabel: 'Date de naissance' },
    { key: 'dateExpiration', labelKey: 'OCR.FIELD_DATE_EXPIRATION', fallbackLabel: "Date d'expiration" },
  ],
};

@Component({
  selector: 'app-ocr-result',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    MatButtonModule,
    MatChipsModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatProgressSpinnerModule,
    TranslateModule,
  ],
  templateUrl: './ocr-result.component.html',
  styleUrl: './ocr-result.component.scss',
})
export class OcrResultComponent implements OnChanges {
  private readonly fb = inject(FormBuilder);

  @Input() result: OcrAnalyzeResponse | null = null;
  @Input() analyzing = false;
  @Input() errorMessage = '';
  @Input() profileFirstName = '';
  @Input() profileLastName = '';
  @Input() saving = false;

  @Output() confirmed = new EventEmitter<OcrConfirmPayload>();

  readonly showRawText = signal(false);
  readonly isConfirmed = signal(false);
  private readonly formValuesTick = signal(0);

  form: FormGroup<Record<string, FormControl<string>>> = this.fb.group({});
  fields: OcrFieldDef[] = [];

  readonly confidencePercent = computed(() =>
    this.result ? Math.round((this.result.confiance ?? 0) * 100) : 0,
  );

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['result']) {
      this.isConfirmed.set(false);
      this.showRawText.set(false);
      this.rebuildForm();
    }
  }

  get confidenceLevel(): 'high' | 'medium' | 'low' {
    const score = this.result?.confiance ?? 0;
    if (score >= 0.85) return 'high';
    if (score >= 0.7) return 'medium';
    return 'low';
  }

  get requiresManualVerification(): boolean {
    if (!this.result) return false;
    return this.result.confiance < 0.7 || this.result.verificationManuelleRequise;
  }

  get profileComparison(): { matches: boolean; label: string; details: string[] } {
    void this.formValuesTick();
    if (!this.result) {
      return { matches: true, label: '', details: [] };
    }
    const formNom = this.form.controls['nom']?.value ?? '';
    const formPrenom = this.form.controls['prenom']?.value ?? '';

    const discrepancies: string[] = [];
    if (this.profileLastName && (!formNom || this.normalize(this.profileLastName) !== this.normalize(formNom))) {
      discrepancies.push(`Nom (${formNom || 'absent'} ≠ ${this.profileLastName})`);
    }
    if (this.profileFirstName && (!formPrenom || this.normalize(this.profileFirstName) !== this.normalize(formPrenom))) {
      discrepancies.push(`Prénom (${formPrenom || 'absent'} ≠ ${this.profileFirstName})`);
    }

    if (discrepancies.length === 0 && (this.profileLastName || this.profileFirstName)) {
      return { matches: true, label: 'Informations confirmées', details: [] };
    }

    if (discrepancies.length > 0) {
      return { matches: false, label: 'Veuillez vérifier', details: discrepancies };
    }

    if (this.result.validationCroisee && !this.result.validationCroisee.valide) {
      return {
        matches: false,
        label: 'Veuillez vérifier',
        details: this.result.validationCroisee.ecarts ?? [],
      };
    }

    return { matches: true, label: 'Informations confirmées', details: [] };
  }

  toggleRawText(): void {
    this.showRawText.update((v) => !v);
  }

  onConfirm(): void {
    if (!this.result) return;
    const updatedChamps: Record<string, unknown> = { ...this.result.champs };
    for (const field of this.fields) {
      const val = this.form.controls[field.key]?.value?.trim() ?? '';
      if (field.key === 'categories') {
        updatedChamps[field.key] = val
          ? val.split(',').map((c) => c.trim()).filter(Boolean)
          : [];
      } else {
        updatedChamps[field.key] = val;
      }
    }
    this.isConfirmed.set(true);
    this.confirmed.emit({
      documentType: this.result.documentType,
      champs: updatedChamps,
      ocrResultId: this.result.id,
    });
  }

  private rebuildForm(): void {
    if (!this.result) {
      this.fields = [];
      this.form = this.fb.group({});
      return;
    }

    const docType = this.result.documentType || 'CIN';
    this.fields = FIELDS_BY_TYPE[docType] ?? FIELDS_BY_TYPE.CIN;

    const controls: Record<string, FormControl<string>> = {};
    for (const def of this.fields) {
      let rawVal = this.result.champs?.[def.key];
      if (def.key === 'numeroPasseport' && !rawVal) {
        rawVal = this.result.champs?.['numero'];
      }
      const strVal = Array.isArray(rawVal)
        ? rawVal.join(', ')
        : rawVal !== null && rawVal !== undefined
          ? String(rawVal)
          : '';
      const ctrl = this.fb.nonNullable.control(strVal);
      ctrl.valueChanges.subscribe(() => this.formValuesTick.update((n) => n + 1));
      controls[def.key] = ctrl;
    }
    this.form = this.fb.group(controls);
    this.formValuesTick.update((n) => n + 1);
  }

  private normalize(value: string): string {
    return value
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .replace(/[^A-Za-z0-9\u0600-\u06FF]/g, '')
      .toUpperCase();
  }
}
