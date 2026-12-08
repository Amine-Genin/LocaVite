#!/usr/bin/env python3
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
        print(
            f"ERROR: ZAP JSON report not found for scan '{args.scan_type}': {report_path.name}",
            file=sys.stderr,
        )
        return 2

    with report_path.open("r", encoding="utf-8-sig") as handle:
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
    return 0


if __name__ == "__main__":
    sys.exit(main())
