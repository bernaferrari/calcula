#!/usr/bin/env python3
"""Check resource and Play listing completeness for Calcula's supported languages."""

import json
import plistlib
import re
from pathlib import Path
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
RESOURCES = ROOT / "shared/src/commonMain/composeResources"
STORE = ROOT / "store-listing"
ANDROID_NAME = "{http://schemas.android.com/apk/res/android}name"
PLACEHOLDER = re.compile(r"%\d+\$[a-z]")
LOCALES = {
    "en-US": ("values", "en", "en"),
    "de-DE": ("values-de", "de", "de"),
    "es-ES": ("values-es", "es", "es"),
    "fr-FR": ("values-fr", "fr", "fr"),
    "it-IT": ("values-it", "it", "it"),
    "ja-JP": ("values-ja", "ja", "ja"),
    "pt-BR": ("values-pt-rBR", "pt-BR", "pt-BR"),
    "zh-CN": ("values-zh", "zh-CN", "zh-Hans"),
    "zh-TW": ("values-zh-rTW", "zh-TW", "zh-Hant"),
    "ko-KR": ("values-ko", "ko", "ko"),
    "id": ("values-id", "id", "id"),
}


def read_resources(directory):
    results = {}
    for file in (RESOURCES / directory).glob("*.xml"):
        for node in ET.parse(file).getroot():
            resource = (node.tag, node.attrib["name"])
            assert resource not in results, f"{file}: duplicate {resource}"
            entries = ["".join(child.itertext()) for child in node] if len(node) else [node.text or ""]
            assert all(value.strip() for value in entries), f"{file}: empty {resource}"
            results[resource] = entries
    return results


def check_listing(locale):
    directory = STORE / locale
    listing = json.loads((directory / "listing.json").read_text())
    for key, file, limit in (
        ("title", "title.txt", 30),
        ("shortDescription", "short-description.txt", 80),
        ("fullDescription", "full-description.txt", 4000),
    ):
        value = listing[key]
        assert 0 < len(value.strip()) <= limit, f"{locale}: invalid {key}"
        assert (directory / file).read_text() == value + "\n", f"{locale}: regenerate {file}"


def main():
    android_config = ET.parse(ROOT / "androidApp/src/main/res/xml/locales_config.xml").getroot()
    ios_config = plistlib.loads((ROOT / "iosApp/iosApp/Info.plist").read_bytes())
    studio_config = json.loads((STORE / "studio.json").read_text())
    assert {node.attrib[ANDROID_NAME] for node in android_config} == {v[1] for v in LOCALES.values()}, (
        "Android locales_config.xml differs from the supported locale list"
    )
    assert set(ios_config["CFBundleLocalizations"]) == {v[2] for v in LOCALES.values()}, (
        "iOS CFBundleLocalizations differs from the supported locale list"
    )
    assert set(studio_config["locales"]) == set(LOCALES), (
        "Play listing locales in studio.json differ from the supported locale list"
    )

    english = read_resources("values")
    assert english
    for locale, (directory, _, _) in LOCALES.items():
        translated = read_resources(directory)
        missing = sorted(english.keys() - translated.keys())
        extra = sorted(translated.keys() - english.keys())
        assert not (missing or extra), f"{locale}: missing {missing}, extra {extra}"
        for resource, entries in translated.items():
            expected = {tuple(sorted(PLACEHOLDER.findall(value))) for value in english[resource]}
            assert all(tuple(sorted(PLACEHOLDER.findall(value))) in expected for value in entries), (
                f"{locale}: formatting arguments differ for {resource}"
            )
        check_listing(locale)

    assert read_resources("values-b+zh+Hant") == read_resources("values-zh-rTW"), (
        "Keep Traditional Chinese script and region translations in sync"
    )
    print(f"Checked {len(english)} resources and Play listing text in {len(LOCALES)} locales.")


if __name__ == "__main__":
    main()
