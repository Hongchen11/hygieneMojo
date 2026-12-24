#!/usr/bin/env bash
# runs the plugin on the projects in real-projects.txt and keeps the reports
#   collect-findings.sh download <projects>
#   collect-findings.sh run <projects> <checkout of the plugin> <folder for the reports>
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
mkdir -p "$reports"
reports=$(cd "$reports" && pwd)

mvn -B -ntp -q -f "$plugin/pom.xml" clean install -DskipTests -Dinvoker.skip=true
version=$(mvn -B -q -f "$plugin/pom.xml" help:evaluate -Dexpression=project.version -DforceStdout)
# up to 0.7.3 it was another one
group=$(mvn -B -q -f "$plugin/pom.xml" help:evaluate -Dexpression=project.groupId -DforceStdout)

for folder in "$projects"/*/; do
  name=$(basename "$folder")
  rm -rf "$folder/target"
  # the root project is enough, it scans the files of all modules. the log can hold parts of the scanned
  # files, so it is kept out of the output
  (cd "$folder" && mvn -B -ntp -N "$group:hygiene-maven-plugin:$version:check" \
    -Dhygiene.failOnError=false -Dhygiene.checkSystemOut=true -Dhygiene.checkTodos=true) \
    > "$reports/$name.log" 2>&1 || echo "$name: the build failed"
  if [ -f "$folder/target/hygiene-report.json" ]; then
    cp "$folder/target/hygiene-report.json" "$reports/$name.json"
  fi
done
