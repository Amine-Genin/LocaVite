{{/*
Expand the name of the chart.
*/}}
{{- define "locavite.name" -}}
{{- default .Chart.Name .Values.nameOverride | trunc 63 | trimSuffix "-" }}
{{- end }}

{{/*
Create a default fully qualified app name.
*/}}
{{- define "locavite.fullname" -}}
{{- if .Values.fullnameOverride }}
{{- .Values.fullnameOverride | trunc 63 | trimSuffix "-" }}
{{- else }}
{{- $name := default .Chart.Name .Values.nameOverride }}
{{- if contains $name .Release.Name }}
{{- .Release.Name | trunc 63 | trimSuffix "-" }}
{{- else }}
{{- printf "%s-%s" .Release.Name $name | trunc 63 | trimSuffix "-" }}
{{- end }}
{{- end }}
{{- end }}

{{/*
Create chart name and version as used by the chart label.
*/}}
{{- define "locavite.chart" -}}
{{- printf "%s-%s" .Chart.Name .Chart.Version | replace "+" "_" | trunc 63 | trimSuffix "-" }}
{{- end }}

{{/*
Common labels shared across all chart resources.
*/}}
{{- define "locavite.labels" -}}
helm.sh/chart: {{ include "locavite.chart" . }}
app.kubernetes.io/part-of: {{ .Values.global.partOf | default "locavite" }}
app.kubernetes.io/version: {{ .Chart.AppVersion | quote }}
app.kubernetes.io/managed-by: {{ .Release.Service }}
app.kubernetes.io/instance: {{ .Release.Name }}
environment: {{ .Values.global.environment | default "dev" }}
{{- end }}

{{/*
Component-specific metadata labels. Expects dict: "root" (.) and "component" ("backend" | "frontend").
*/}}
{{- define "locavite.componentLabels" -}}
{{- $component := .component -}}
{{- with .root }}
app.kubernetes.io/name: {{ printf "%s-%s" (include "locavite.fullname" .) $component | trunc 63 | trimSuffix "-" }}
app.kubernetes.io/component: {{ $component }}
{{ include "locavite.labels" . }}
{{- end }}
{{- end }}

{{/*
Component selector labels (immutable across upgrades). Expects dict: "root" (.) and "component" ("backend" | "frontend").
*/}}
{{- define "locavite.componentSelectorLabels" -}}
{{- $component := .component -}}
{{- with .root }}
app.kubernetes.io/name: {{ printf "%s-%s" (include "locavite.fullname" .) $component | trunc 63 | trimSuffix "-" }}
app.kubernetes.io/instance: {{ .Release.Name }}
app.kubernetes.io/component: {{ $component }}
{{- end }}
{{- end }}

{{/*
Full name for a component resource (e.g. locavite-backend, locavite-frontend).
*/}}
{{- define "locavite.componentName" -}}
{{- printf "%s-%s" (include "locavite.fullname" .root) .component | trunc 63 | trimSuffix "-" }}
{{- end }}

{{/*
ServiceAccount name for the backend.
*/}}
{{- define "locavite.serviceAccountName" -}}
{{- if .Values.serviceAccount.create }}
{{- default (printf "%s-backend-sa" (include "locavite.fullname" .)) .Values.serviceAccount.name }}
{{- else }}
{{- default "default" .Values.serviceAccount.name }}
{{- end }}
{{- end }}

{{/*
Name of the backend Secret / SealedSecret.
*/}}
{{- define "locavite.backendSecretName" -}}
{{- if .Values.secrets.existingSecret }}
{{- .Values.secrets.existingSecret }}
{{- else }}
{{- default (printf "%s-backend-secrets" (include "locavite.fullname" .)) .Values.secrets.sealedSecrets.name }}
{{- end }}
{{- end }}
