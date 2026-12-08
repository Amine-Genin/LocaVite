#!/usr/bin/env python3
"""Valide un rapport JSON OWASP ZAP et fait échouer la CI si une alerte High ou Critical est détectée."""

import json
import sys
from pathlib import Path


def main() -> int:
    if len(sys.argv) < 2:
        print("Usage: check-zap-report.py <path-to-zap-report.json>", file=sys.stderr)
        return 2

    report_path = Path(sys.argv[1])
    if not report_path.exists():
        print(f"Rapport ZAP introuvable: {report_path}", file=sys.stderr)
        return 2

    data = json.loads(report_path.read_text(encoding="utf-8-sig"))
    counts = {"High": 0, "Medium": 0, "Low": 0, "Informational": 0}
    high_or_critical = []

    for site in data.get("site", []):
        for alert in site.get("alerts", []):
            risk_code = int(alert.get("riskcode", 0))
            risk_desc = str(alert.get("riskdesc", ""))
            name = str(alert.get("alert") or alert.get("name") or "Unknown")

            if risk_code >= 3 or "Critical" in risk_desc or "High" in risk_desc:
                counts["High"] += 1
                high_or_critical.append(f"- [{risk_desc}] {name} (pluginid={alert.get('pluginid')})")
            elif risk_code == 2:
                counts["Medium"] += 1
            elif risk_code == 1:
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
