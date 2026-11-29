{{- define "razao.name" -}}razao{{- end -}}

{{- define "razao.fullname" -}}
{{- printf "%s" .Release.Name | trunc 63 | trimSuffix "-" -}}
{{- end -}}

{{- define "razao.labels" -}}
app.kubernetes.io/name: {{ include "razao.name" . }}
app.kubernetes.io/instance: {{ .Release.Name }}
app.kubernetes.io/version: {{ .Chart.AppVersion | quote }}
app.kubernetes.io/managed-by: {{ .Release.Service }}
helm.sh/chart: {{ printf "%s-%s" .Chart.Name .Chart.Version }}
{{- end -}}

{{- define "razao.selectorLabels" -}}
app.kubernetes.io/name: {{ include "razao.name" . }}
app.kubernetes.io/instance: {{ .Release.Name }}
app.kubernetes.io/component: api
{{- end -}}

{{- define "razao.calculadora.selectorLabels" -}}
app.kubernetes.io/name: {{ include "razao.name" . }}
app.kubernetes.io/instance: {{ .Release.Name }}
app.kubernetes.io/component: calculadora
{{- end -}}
