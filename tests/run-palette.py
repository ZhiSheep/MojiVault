"""Check Android launch resources and contrast against the shared View/Compose palette."""
import re
from pathlib import Path
from xml.etree import ElementTree

main = Path(__file__).resolve().parents[1] / "app/src/main"
tokens = (main / "java/app/moji/vault/DesignTokens.java").read_text()
palette = tokens.split("MIST_PALETTE =", 1)[1].split("};", 1)[0]
rows = re.findall(r"\{([^{}]+)\}", palette)
assert len(rows) == 2


def luminance(hex_color):
    channels = [channel / 255 for channel in bytes.fromhex(hex_color)]
    linear = [x / 12.92 if x <= .04045 else ((x + .055) / 1.055) ** 2.4 for x in channels]
    return sum(c * w for c, w in zip(linear, (.2126, .7152, .0722)))


def contrast(a, b):
    low, high = sorted((luminance(a), luminance(b)))
    return (high + .05) / (low + .05)


for folder, row in zip(("values-night", "values"), rows):
    page, paper, raised, text, muted, accent, action, label = re.findall(r"0xff([a-f0-9]{6})", row)
    resources = ElementTree.parse(main / "res" / folder / "mist.xml")
    values = {node.attrib["name"]: node.text.lower() for node in resources.getroot()}
    assert values["mist_window"] == "#" + page
    assert values["mist_action"] == "#" + action
    assert values["mist_light_bars"] == str(luminance(page) > .42).lower()
    pairs = [(fg, bg) for fg in (text, muted, accent) for bg in (page, paper, raised)]
    pairs.append((label, action))
    for fg, bg in pairs:
        assert contrast(fg, bg) >= 4.5, (folder, fg, bg)
    print(folder, "minimum contrast %.2f:1" % min(contrast(*pair) for pair in pairs))
