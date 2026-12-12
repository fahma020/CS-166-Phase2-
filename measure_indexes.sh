#!/bin/bash
# CS 166 Phase 2 Indexing analysis::
# Runs index_analysis.sql on the large database, saves the plans to index_analysis_output.txt,
# and prints the average of the 3 timed runs for each query to measure_output.txt
#   ./measure_indexes.sh recipefinder_big
# made small file with AI help to run all our testing files with ease and saving outputs to look at later
cd "$(dirname "$0")"
psql -X -d "${1:?Usage: ./measure_indexes.sh <database>}" -f index_analysis.sql > index_analysis_output.txt 2>&1

# Skip the warm-up run, then average the next 3 (or mark cancelled)
awk '
/^Without index/ { print "=== Without indexes ===" }
/^With index/    { print "\n=== With indexes ===" }
/^Tradeoff/      { exit }
/^(Pantry Search|Cook now|Expiring soon|Spend by store|never tried|Recipe search)/ { q = $0 }
/Execution Time|canceling statement/ {
    n[q]++
    if (n[q] == 1) next
    t = /canceling/ ? "cancelled" : $3
    runs[q] = runs[q] " " t
    if (t == "cancelled") cancel[q] = 1; else sum[q] += t
    if (n[q] == 4) {
        printf "%-30s %s   average: %s\n", q, runs[q], cancel[q] ? "over 60000 (cancelled)" : sprintf("%.2f ms", sum[q] / 3)
        delete n[q]; delete runs[q]; delete sum[q]; delete cancel[q]
    }
}' index_analysis_output.txt | tee measure_output.txt
