#!/usr/bin/env python3
<<<<<<< Updated upstream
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
=======
"""Validate OWASP ZAP JSON report and fail CI on High or Critical vulnerabilities."""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path
from typing import Any
from urllib.parse import urlparse

REPORTS_DIR = (Path(__file__).resolve().parent / "zap-reports").resolve()

# Explicit allowlist prevents path traversal via CLI arguments (SonarCloud S2083)
ALLOWED_REPORT_FILES: dict[str, Path] = {
    "baseline": REPORTS_DIR / "report_json.json",
    "full": REPORTS_DIR / "full_report_json.json",
}

# Plugin 10062 false-positives on SHA-1 hashes inside Angular's static service worker manifest
PWA_MANIFEST_PATH = "/ngsw.json"


def parse_risk_level(alert: dict[str, Any]) -> str:
    """Return normalized risk level without confusing confidence '(High)' with severity."""
    risk_desc = str(alert.get("riskdesc", "")).strip()
    severity_part = risk_desc.split("(", 1)[0].strip().lower()
    if severity_part:
        return severity_part

    risk_code = str(alert.get("riskcode", "0")).strip()
    return {
        "4": "critical",
        "3": "high",
        "2": "medium",
        "1": "low",
        "0": "informational",
    }.get(risk_code, "informational")


def is_high_or_critical(alert: dict[str, Any]) -> bool:
    """Return True if alert severity is High (riskcode >= 3) or Critical."""
    level = parse_risk_level(alert)
    if level in {"high", "critical"}:
        return True
    try:
        return int(str(alert.get("riskcode", "0")).strip()) >= 3
    except ValueError:
        return False


def is_ngsw_false_positive(alert: dict[str, Any]) -> bool:
    """Ignore plugin 10062 only when every instance targets /ngsw.json SHA-1 asset hashes."""
    if str(alert.get("pluginid", "")).strip() != "10062":
        return False
    instances = alert.get("instances") or []
    if not isinstance(instances, list) or not instances:
        return False
    uris = [str(item.get("uri", "")).strip() for item in instances if isinstance(item, dict)]
    if not uris:
        return False
    return all(urlparse(uri).path.endswith(PWA_MANIFEST_PATH) for uri in uris)


def resolve_report_path(scan_type: str) -> Path:
    """Resolve report path exclusively from fixed allowlist inside REPORTS_DIR."""
    if scan_type not in ALLOWED_REPORT_FILES:
        raise ValueError(f"Unsupported scan type: {scan_type}")
    candidate = ALLOWED_REPORT_FILES[scan_type].resolve(strict=False)
    if candidate.parent != REPORTS_DIR:
        raise ValueError("Resolved report path escapes reports directory")
    return candidate


def evaluate_report(data: dict[str, Any]) -> tuple[list[dict[str, Any]], dict[str, int]]:
    """Classify alerts into severity counts and collect High/Critical blocking findings."""
    counts = {"high_critical": 0, "medium": 0, "low": 0, "info": 0}
    blocking: list[dict[str, Any]] = []

    for site in data.get("site") or []:
        if not isinstance(site, dict):
            continue
        for alert in site.get("alerts") or []:
            if not isinstance(alert, dict):
                continue
            if is_ngsw_false_positive(alert):
                print(
                    "INFO: Ignored plugin 10062 false positive scoped solely to /ngsw.json SHA-1 manifest."
                )
                continue

            level = parse_risk_level(alert)
            if is_high_or_critical(alert):
                counts["high_critical"] += 1
                blocking.append(alert)
            elif level == "medium":
                counts["medium"] += 1
            elif level == "low":
                counts["low"] += 1
            else:
                counts["info"] += 1

    return blocking, counts


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Validate OWASP ZAP JSON scan report")
    parser.add_argument(
        "--scan-type",
        choices=sorted(ALLOWED_REPORT_FILES.keys()),
        default="baseline",
        help="Scan report profile to validate (baseline or full)",
    )
    args = parser.parse_args(argv)

    try:
        report_path = resolve_report_path(args.scan_type)
    except ValueError as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 2

    if not report_path.is_file():
        print(f"ERROR: ZAP JSON report not found for scan '{args.scan_type}': {report_path.name}", file=sys.stderr)
        return 2

    with report_path.open("r", encoding="utf-8") as handle:
        data = json.load(handle)

    blocking, counts = evaluate_report(data)
    if blocking:
        print("FAIL: High/Critical OWASP ZAP vulnerabilities detected:")
        for alert in blocking:
            risk_desc = alert.get("riskdesc", "High")
            name = alert.get("name") or alert.get("alert") or "Unknown"
            plugin_id = alert.get("pluginid", "unknown")
            print(f"- [{risk_desc}] {name} (pluginid={plugin_id})")
        print(
            f"OWASP ZAP Summary -> High/Critical: {counts['high_critical']}, "
            f"Medium: {counts['medium']}, Low: {counts['low']}, Info: {counts['info']}"
        )
        return 1

    print(
        f"PASS: 0 High/Critical vulnerabilities. OWASP ZAP Summary -> "
        f"High/Critical: {counts['high_critical']}, Medium: {counts['medium']}, "
        f"Low: {counts['low']}, Info: {counts['info']}"
    )
>>>>>>> Stashed changes
    return 0


if __name__ == "__main__":
<<<<<<< Updated upstream
    raise SystemExit(main())
=======
    sys.exit(main())
>>>>>>> Stashed changes
