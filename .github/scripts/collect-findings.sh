#!/usr/bin/env bash
# runs the plugin on the projects in real-projects.txt and keeps the reports
#   collect-findings.sh download <projects>
#   collect-findings.sh run <projects> <checkout of the plugin> <folder for the reports> [<runs>]
# with several runs, <project>.seconds has the time of the fastest one. a computer that is busy with
# something else makes a run slower, but never faster
set -euo pipefail

list=$(cd "$(dirname "$0")/.." && pwd)/real-projects.txt
projects=$2

if [ "$1" = download ]; then
  grep -v '^#' "$list" | while read -r repository commit; do
    folder=$projects/${repository#*/}
    git init -q "$folder"
    git -C "$folder" fetch -q --depth 1 "https://github.com/$repository" "$commit"
    git -C "$folder" checkout -q FETCH_HEAD
    echo "$repository: $(git -C "$folder" ls-files | wc -l) files"
  done
  exit
fi

plugin=$3
reports=$4
runs=${5:-1}
mkdir -p "$reports"
reports=$(cd "$reports" && pwd)

mvn -B -ntp -q -f "$plugin/pom.xml" clean install -DskipTests -Dinvoker.skip=true
version=$(mvn -B -q -f "$plugin/pom.xml" help:evaluate -Dexpression=project.version -DforceStdout)
# up to 0.7.3 it was another one
group=$(mvn -B -q -f "$plugin/pom.xml" help:evaluate -Dexpression=project.groupId -DforceStdout)

for folder in "$projects"/*/; do
  name=$(basename "$folder")
  rm -rf "$folder/target"
  rm -f "$reports/$name.seconds"
  # the root project is enough, it scans the files of all modules. the log can hold parts of the scanned
  # files, so it is kept out of the output
  check() {
    (cd "$folder" && mvn -B -ntp -N "$group:hygiene-maven-plugin:$version:check" \
      -Dhygiene.failOnError=false -Dhygiene.checkSystemOut=true -Dhygiene.checkTodos=true) \
      > "$reports/$name.log" 2>&1 || echo "$name: the build failed"
  }
  # with fewer digits, bash 5.3 writes 1.9996 seconds as "1.:00". older ones write three digits anyway
  TIMEFORMAT=%6R
  for ((i = 0; i < runs; i++)); do
    { time check >&3; } 3>&1 2>> "$reports/$name.seconds"
  done
  sort -n "$reports/$name.seconds" | head -1 > "$reports/$name.best"
  mv "$reports/$name.best" "$reports/$name.seconds"
  if [ -f "$folder/target/hygiene-report.json" ]; then
    cp "$folder/target/hygiene-report.json" "$reports/$name.json"
  fi
done
