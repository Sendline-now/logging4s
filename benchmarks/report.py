"""Turns a results directory of run-linux.sh into the charts and tables of BENCHMARKS.md.

python3 benchmarks/report.py target/jmh-<date>                                           # print the tables
python3 benchmarks/report.py target/jmh-<date> --write BENCHMARKS.md --write README.md   # fill in the marked tables
The charts go to benchmarks/charts, or to the directory given with --charts.
"""

import argparse
import json
import re
from html import escape
from pathlib import Path

SCHEMES = {
    "light": dict(text="#11151a", muted="#56606c", line="#aab4bf", accent="#7c6228", other="#8a96a3"),
    "dark": dict(text="#f1f3f5", muted="#959fab", line="#3f4a57", accent="#e5b54a", other="#667382"),
}
NO_BREAK = " "
NS = {"ns/op": 1, "us/op": 1e3, "ms/op": 1e6}
MARKER = re.compile(r"<!-- report:([\w-]+) -->\r?\n.*?<!-- /report -->", re.S)

OPERATIONS = [
    ("debugWhenOff", "A debug call below the level"),
    ("infoWithFields", "An info line with five fields"),
    ("errorWithException", "An error line with a stack trace"),
    ("infoInRequest", "An info line inside a request"),
]
FLOOR = ("slf4j", "Plain SLF4J")
GROUPS = {
    "direct": [FLOOR, ("logging4s", "**logging4s**"), ("scribe", "scribe")],
    "cats": [FLOOR, ("logging4s-cats", "**logging4s**"), ("log4cats", "log4cats")],
    "zio": [FLOOR, ("logging4s-zio", "**logging4s**"), ("zio-logging", "zio-logging")],
}
RUNTIMES = [
    FLOOR,
    ("logging4s", "No effect"),
    ("logging4s-cats", "cats-effect"),
    ("logging4s-zio", "ZIO"),
    ("logging4s-kyo", "Kyo"),
    ("logging4s-rapid", "rapid"),
]
LOGGERS = [
    ("slf4j", "Plain SLF4J + Logback", "SLF4J + Logback"),
    ("logging4s", "**logging4s**, no effect", "logging4s"),
    ("scribe", "scribe", "scribe"),
    ("logging4s-cats", "**logging4s**, cats-effect", "logging4s on IO"),
    ("log4cats", "log4cats, cats-effect", "log4cats on IO"),
    ("logging4s-zio", "**logging4s**, ZIO", "logging4s on ZIO"),
    ("zio-logging", "zio-logging, ZIO", "zio-logging"),
]
BACKENDS = [
    ("logback-logstash", "logback, `LogstashEncoder`"),
    ("logback-logging4s", "logback, `Logging4sEncoder`"),
    ("log4j2", "log4j2, `JsonTemplateLayout`"),
    ("console", "console"),
    ("slf4j", "slf4j, with logback behind it"),
]
MESSAGE = [
    ("logback-logstash", "Values in the message and as fields, the default"),
    ("logback-fields-only", "Values only as fields"),
]
CODECS = [
    ("derived", "`derives Loggable`", "derives Loggable"),
    ("jsoniter", "jsoniter-scala", "jsoniter-scala"),
    ("circe", "circe", "circe"),
    ("zio-json", "zio-json", "zio-json"),
    ("play-json", "play-json", "play-json"),
    ("upickle", "upickle", "upickle"),
    ("borer", "borer", "borer"),
    ("weepickle", "weepickle", "weepickle"),
    ("spray-json", "spray-json", "spray-json"),
    ("argonaut", "argonaut", "argonaut"),
    ("fabric", "fabric", "fabric"),
    ("json4s", "json4s", "json4s"),
]


def load(results, suite):
    found = {}
    for row in json.loads((results / f"{suite}.json").read_text()):
        metric = row["primaryMetric"]
        unit = NS[metric["scoreUnit"]]
        key = (row["benchmark"].rsplit(".", 1)[1], *row.get("params", {}).values())
        found[key] = dict(
            time=metric["score"] * unit,
            error=metric["scoreError"] * unit,
            memory=row["secondaryMetrics"]["gc.alloc.rate.norm"]["score"],
        )
    return found


def digits(value):
    return f"{value:,.0f}" if value >= 100 else f"{value:.1f}" if value >= 10 else f"{value:.2f}"


def scaled(values, steps):
    size, unit = next((step for step in steps if max(values) >= step[0]), steps[-1])
    return [f"{value:,.0f} {unit}" if unit == "B" else f"{digits(value / size)} {unit}" for value in values]


def times(values):
    return scaled(values, [(1e6, "ms"), (1e3, "µs"), (1, "ns")])


def sizes(values):
    return scaled(values, [(1 << 20, "MB"), (1 << 10, "KB"), (1, "B")])


def table(corner, columns, rows):
    lines = [f"| {corner} | {' | '.join(columns)} |", f"| --- |{' ---: |' * len(columns)}"]
    for name, cells in rows:
        lines.append(f"| {name} | {' | '.join(cell.replace(' ', NO_BREAK) for cell in cells)} |")
    return "\n".join(lines) + "\n"


def by_row(found, operations, stacks, measure):
    shown = times if measure == "time" else sizes
    rows = [(title, shown([found[(op, stack)][measure] for stack, _ in stacks])) for op, title in operations]
    return table("Operation", [label for _, label in stacks], rows)


def by_column(found, corner, entries, operations, bold=None):
    columns = []
    headings = []
    for op, heading in operations:
        for measure, shown in (("time", times), ("memory", sizes)):
            columns.append(shown([found[(op, key)][measure] for key, *_ in entries]))
            headings.append(f"{heading}: {measure}")
    rows = [(f"**{entry[1]}**" if entry[0] == bold else entry[1], [column[i] for column in columns]) for i, entry in enumerate(entries)]
    return table(corner, headings, rows)


def chart(charts, name, title, description, panels):
    width, left, right, bar, step = 520, 196, 76, 18, 30
    for scheme, ink in SCHEMES.items():
        y, body = 26, []
        for heading, rows in panels:
            body.append(f'<text x="0" y="{y}" font-size="15" font-weight="600" fill="{ink["text"]}">{escape(heading)}</text>')
            top = y + 14
            longest = max(value for _, value, _, _ in rows)
            for i, (label, value, shown, ours) in enumerate(rows):
                row = top + i * step
                length = max(4, value / longest * (width - left - right))
                weight = ' font-weight="600"' if ours else ""
                body.append(f'<text x="{left - 12}" y="{row + 14}" text-anchor="end" font-size="15"{weight} fill="{ink["text"]}">{escape(label)}</text>')
                body.append(
                    f'<path d="M{left} {row}h{length - 4:.1f}a4 4 0 0 1 4 4v{bar - 8}a4 4 0 0 1 -4 4H{left}z" fill="{ink["accent" if ours else "other"]}"/>'
                )
                body.append(f'<text x="{left + length + 8:.1f}" y="{row + 14}" font-size="15"{weight} fill="{ink["text"]}">{escape(shown)}</text>')
            bottom = top + len(rows) * step - (step - bar)
            body.append(f'<path d="M{left} {top - 4}V{bottom + 4}" stroke="{ink["line"]}"/>')
            y = bottom + 46
        height = y - 34
        svg = (
            f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {width} {height}" width="{width}" height="{height}" role="img" '
            f"font-family=\"'IBM Plex Sans', 'Segoe UI', Helvetica, Arial, sans-serif\">\n"
            f"<title>{escape(title)}</title>\n<desc>{escape(description)}</desc>\n" + "\n".join(body) + "\n</svg>\n"
        )
        charts.mkdir(parents=True, exist_ok=True)
        (charts / f"{name}-{scheme}.svg").write_text(svg, encoding="utf8", newline="\n")


def panel(heading, entries, shown):
    values = [value for _, value, _ in entries]
    return heading, [(label, value, text, ours) for (label, value, ours), text in zip(entries, shown(values))]


def blocks(results, charts):
    found = {}
    logger = load(results, "Logger")
    for group, stacks in GROUPS.items():
        for measure in ("time", "memory"):
            found[f"loggers-{group}-{measure}"] = by_row(logger, OPERATIONS, stacks, measure)
    for measure in ("time", "memory"):
        found[f"runtimes-{measure}"] = by_row(logger, OPERATIONS, RUNTIMES, measure)

    info = [logger[("infoWithFields", stack)] for stack, _, _ in LOGGERS]
    cells = zip(times([r["time"] for r in info]), sizes([r["memory"] for r in info]))
    found["readme"] = table("Logger", ["Time", "Memory"], [(name, list(pair)) for (_, name, _), pair in zip(LOGGERS, cells)])

    chart(
        charts,
        "loggers",
        "One JSON log line with five fields, written by seven loggers",
        "Time and memory per line for plain SLF4J, logging4s, scribe, log4cats and zio-logging. Shorter bars are better.",
        [
            panel("Time per line", [(short, logger[("infoWithFields", stack)]["time"], stack.startswith("logging4s")) for stack, _, short in LOGGERS], times),
            panel("Memory per line", [(short, logger[("infoWithFields", stack)]["memory"], stack.startswith("logging4s")) for stack, _, short in LOGGERS], sizes),
        ],
    )

    backend = load(results, "Backend")
    backend_operations = [("fields", "Five fields"), ("wholeOrder", "An order")]
    found["backends"] = by_column(backend, "Backend", BACKENDS, backend_operations)
    found["message"] = by_column(backend, "Configuration", MESSAGE, backend_operations)

    codec = load(results, "Codec")
    ranked = sorted(CODECS, key=lambda entry: codec[("json", entry[0])]["time"])
    found["codecs"] = by_column(codec, "Codec", ranked, [("json", "JSON"), ("message", "Message text")], bold="derived")
    chart(
        charts,
        "codecs",
        "Rendering one order as the JSON of a log line",
        "Time per order for derives Loggable and eleven JSON libraries. Shorter bars are better.",
        [panel("Time to render an order as JSON", [(short, codec[("json", key)]["time"], key == "derived") for key, _, short in ranked], times)],
    )
    return found


def everything(results):
    lines = []
    for path in sorted(results.glob("*.json")):
        if path.stem == "smoke":
            continue
        rows = [
            (f"`{' '.join(key)}`", [times([r["time"]])[0], times([r["error"]])[0], sizes([r["memory"]])[0]])
            for key, r in load(results, path.stem).items()
        ]
        lines.append(f"{path.stem}\n\n" + table("Benchmark", ["Time", "± 99.9%", "Memory"], rows))
    return "\n".join(lines)


def fill(path, found):
    text = path.read_bytes().decode("utf8")
    newline = "\r\n" if "\r\n" in text else "\n"
    used = []

    def replace(match):
        name = match.group(1)
        if name not in found:
            raise SystemExit(f"{path}: no table for the marker {name}")
        used.append(name)
        return f"<!-- report:{name} -->\n\n{found[name]}\n<!-- /report -->".replace("\n", newline)

    updated = MARKER.sub(replace, text)
    path.write_bytes(updated.encode("utf8"))
    print(f"{path}: {', '.join(used) if used else 'no markers'}")


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("results", type=Path)
    parser.add_argument("--write", type=Path, action="append", default=[], help="a markdown file whose report markers to fill in")
    parser.add_argument("--charts", type=Path, default=Path(__file__).parent / "charts", help="where the SVG charts go")
    arguments = parser.parse_args()
    found = blocks(arguments.results, arguments.charts)
    if arguments.write:
        for path in arguments.write:
            fill(path, found)
    else:
        for name, block in found.items():
            print(f"{name}\n\n{block}")
        print(everything(arguments.results))


main()
