#!/usr/bin/env sh
# Usage: ./build.sh [compile|test|demo|serve]   (needs only JDK 17+)
set -eu
cd "$(dirname "$0")"
rm -rf out && mkdir -p out
javac --release 17 -Xlint:all -Werror -d out $(find src -name '*.java')
case "${1:-test}" in
  compile) ;;
  test) java -cp out ratelimiter.TestRunner ;;
  demo) java -cp out ratelimiter.demo.AppWiring ;;
  serve) shift; java -cp out ratelimiter.http.RateLimitServer "$@" ;;
  *) echo "usage: $0 [compile|test|demo|serve]" >&2; exit 2 ;;
esac
