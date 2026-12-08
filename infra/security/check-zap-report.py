#!/usr/bin/env python3
"""Valide le rapport JSON OWASP ZAP et fait échouer la CI si une alerte High ou Critical est détectée."""

import json
import sys
from pathlib import Path

ALLOWED_REPORTS_DIR = (Path(__file__).resolve().parent / "zap-reports").resolve()
DEFAULT_REPORT_NAME = "zap-report.json"
ALLOWED_REPORT_FILES = {
    "zap-report.json": ALLOWED_REPORTS_DIR / "zap-report.json",
    "zap-baseline-report.json": ALLOWED_REPORTS_DIR / "zap-baseline-report.json",
    "zap-full-report.json": ALLOWED_REPORTS_DIR / "zap-full-report.json",
}


def resolve_safe_report_path() -> Path:
    requested = sys.argv[1] if len(sys.argv) > 1 else DEFAULT_REPORT_NAME
    filename = Path(requested).name
    safe_path = ALLOWED_REPORT_FILES.get(filename)
    if safe_path is None:
        raise ValueError(
            f"Nom de rapport non autorisé '{filename}'. Valeurs acceptées : {', '.join(ALLOWED_REPORT_FILES)}"
        )
    return safe_path


def main() -> int:
    try:
        report_path = resolve_safe_report_path()
    except ValueError as exc:
        print(str(exc), file=sys.stderr)
        return 2

    if not report_path.is_file():
        print(f"Rapport ZAP introuvable: {report_path}", file=sys.stderr)
        return 2

    data = json.loads(report_path.read_text(encoding="utf-8-sig"))
    counts = {"High": 0, "Medium": 0, "Low": 0, "Informational": 0}
    high_or_critical = []

    for site in data.get("site", []):
        for alert in site.get("alerts", []):
            risk_code = int(alert.get("riskcode", 0))
            risk_desc = str(alert.get("riskdesc", ""))
            # Format ZAP : "<RiskLevel> (<Confidence>)", ex: "Informational (High)" -> risk_level = "informational"
            risk_level = risk_desc.split("(", 1)[0].strip().lower()
            name = str(alert.get("alert") or alert.get("name") or "Unknown")

            if risk_code >= 3 or risk_level in {"high", "critical"}:
                counts["High"] += 1
                high_or_critical.append(f"- [{risk_desc}] {name} (pluginid={alert.get('pluginid')})")
            elif risk_code == 2 or risk_level == "medium":
                counts["Medium"] += 1
            elif risk_code == 1 or risk_level == "low":
                counts["Low"] += 1
            else:
                counts["Informational"] += 1

    print(
        f"OWASP ZAP Summary -> High/Critical: {counts['High']}, "
        f"Medium: {counts['Medium']}, Low: {counts['Low']}, Info: {counts['Informational']}"
    )

    if high_or_critical:
        print("FAIL: Vulnérabilités High/Critical détectées :", file=sys.stderr)
        for item in high_or_critical:
            print(item, file=sys.stderr)
        return 1

    print("PASS: Aucune vulnérabilité High ou Critical détectée.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
