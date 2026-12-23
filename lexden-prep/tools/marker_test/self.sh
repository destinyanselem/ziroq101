#!/bin/sh
# Points of the given questions that the marker does not recognise in their own words: self.sh bio-t1 chem-t1
cd "$(dirname "$0")/../.." && python3 tools/marker_test/run.py 900 answers.tsv | grep MISS | grep -E "$(echo "$@" | tr ' ' '|')"
