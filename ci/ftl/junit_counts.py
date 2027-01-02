"""Emit only aggregate counts from one private Test Lab JUnit report."""
import sys
from xml.parsers import expat

LIMIT = 1024 * 1024


def summary(stream):
    data = stream.read(LIMIT + 1)
    if len(data) > LIMIT:
        # Drain the pipe so the storage client's broken-pipe exit cannot hide the size warning.
        while stream.read(65536):
            pass
        return "JUnit report exceeds 1 MiB."

    counts = {"testcase": 0, "failure": 0, "error": 0}

    def count(name, _attributes):
        tag = name.rsplit("}", 1)[-1]
        if tag in counts:
            counts[tag] += 1

    def reject_doctype(*_args):
        raise ValueError("Unexpected document type")

    parser = expat.ParserCreate(namespace_separator="}")
    parser.StartDoctypeDeclHandler = reject_doctype
    parser.StartElementHandler = count
    try:
        parser.Parse(data, True)
    except (expat.ExpatError, ValueError, LookupError):
        return "JUnit report could not be parsed."
    if not counts["testcase"]:
        return "JUnit test cases unavailable."
    return "JUnit tests {testcase}, failures {failure}, errors {error}.".format(**counts)


if __name__ == "__main__":
    print(summary(sys.stdin.buffer))
