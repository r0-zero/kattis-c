#!/usr/bin/env bash
# kt - build and test Kattis/CSES solutions in this repo.
#
#   ./kt new <id> [url]       create <id>.c from template.c
#   ./kt fetch <id>           download Kattis samples into .samples/<id>/
#   ./kt test [-e EPS] [-t SEC] [id...]
#                             build and run every sample; no id = every solution
#
# Cases are read from .samples/<id>/ (downloaded Kattis samples, not tracked)
# and tests/<id>/ (your own cases, e.g. for CSES). A case is NAME.in plus
# NAME.ans or NAME.out. Output is compared token by token, so trailing spaces
# and a missing final newline do not matter. With -e, numeric tokens may
# differ by EPS (absolute or relative), as in Kattis float problems.

set -u

ROOT=$(cd "$(dirname "$0")" && pwd)
BUILD="$ROOT/build"
CC=${CC:-gcc}
CFLAGS=${CFLAGS:-"-O2 -std=gnu2x -Wall -Wextra -Wno-unused-result -g"}

if [ -t 1 ]; then
	GREEN=$'\e[32m' RED=$'\e[31m' YELLOW=$'\e[33m' RESET=$'\e[0m'
else
	GREEN='' RED='' YELLOW='' RESET=''
fi

die()
{
	echo "kt: $*" >&2
	exit 2
}

cmd_new()
{
	local id=${1:-} url=${2:-}
	[ -n "$id" ] || die "usage: ./kt new <id> [url]"
	[ -n "$url" ] || url="https://open.kattis.com/problems/$id"
	local file="$ROOT/$id.c"
	[ -e "$file" ] && die "$id.c already exists"
	sed -e "s|PROBLEM_ID|$id|" -e "s|PROBLEM_URL|$url|" "$ROOT/template.c" > "$file"
	echo "created $id.c"
	case $url in
	*open.kattis.com*) cmd_fetch "$id" || true ;;
	*) echo "add cases as tests/$id/1.in and tests/$id/1.ans" ;;
	esac
}

cmd_fetch()
{
	local id=${1:-}
	[ -n "$id" ] || die "usage: ./kt fetch <id>"
	local dir="$ROOT/.samples/$id" zip
	zip=$(mktemp) || die "mktemp failed"
	if ! curl -fsSL -o "$zip" \
		"https://open.kattis.com/problems/$id/file/statement/samples.zip"; then
		rm -f "$zip"
		echo "kt: could not download samples for $id" >&2
		return 1
	fi
	rm -rf "$dir"
	mkdir -p "$dir"
	unzip -qo -j "$zip" -d "$dir" || { rm -f "$zip"; die "bad samples.zip for $id"; }
	rm -f "$zip"
	echo "fetched $(ls "$dir"/*.in 2>/dev/null | wc -l) sample(s) for $id"
}

# compare_output EXPECTED GOT EPS -> exit 0 when equal
compare_output()
{
	awk -v eps="$3" '
	function isnum(s) {
		return s ~ /^[-+]?([0-9]+\.?[0-9]*|\.[0-9]+)([eE][-+]?[0-9]+)?$/
	}
	function abs(x) { return x < 0 ? -x : x }
	FNR == NR { for (i = 1; i <= NF; i++) exp_tok[ne++] = $i; next }
	{ for (i = 1; i <= NF; i++) got_tok[ng++] = $i }
	END {
		if (ne != ng)
			exit 1
		for (k = 0; k < ne; k++) {
			a = exp_tok[k]; b = got_tok[k]
			if (a == b)
				continue
			if (eps != "" && isnum(a) && isnum(b)) {
				d = abs(a - b)
				if (d <= eps + 0 || d <= (eps + 0) * abs(a))
					continue
			}
			exit 1
		}
	}' "$1" "$2"
}

# list_cases ID -> prints every .in that has an answer file
list_cases()
{
	local f
	for f in "$ROOT/.samples/$1"/*.in "$ROOT/tests/$1"/*.in; do
		[ -e "$f" ] || continue
		if [ -e "${f%.in}.ans" ] || [ -e "${f%.in}.out" ]; then
			echo "$f"
		fi
	done
}

# test_one ID EPS TIMEOUT -> exit 0 when every case passes
test_one()
{
	local id=$1 eps=$2 limit=$3
	local src="$ROOT/$id.c" bin="$BUILD/$id"

	[ -e "$src" ] || { echo "${RED}$id: no $id.c${RESET}"; return 1; }
	mkdir -p "$BUILD"
	if ! $CC $CFLAGS -o "$bin" "$src" -lm; then
		echo "${RED}$id: compile error${RESET}"
		return 1
	fi

	if [ -z "$(list_cases "$id")" ] && [ ! -d "$ROOT/tests/$id" ]; then
		cmd_fetch "$id" >/dev/null 2>&1 || true
	fi

	local cases fail=0 total=0 in ans got t0 t1 ms status
	cases=$(list_cases "$id")
	if [ -z "$cases" ]; then
		echo "${YELLOW}$id: no cases (./kt fetch $id or add tests/$id/1.in + 1.ans)${RESET}"
		return 1
	fi

	got=$(mktemp)
	while IFS= read -r in; do
		total=$((total + 1))
		ans=${in%.in}.ans
		[ -e "$ans" ] || ans=${in%.in}.out
		t0=$(date +%s%N)
		timeout "$limit" "$bin" < "$in" > "$got" 2>/dev/null
		status=$?
		t1=$(date +%s%N)
		ms=$(( (t1 - t0) / 1000000 ))
		local name=${in#"$ROOT/"}
		if [ $status -eq 124 ]; then
			echo "  ${RED}TLE${RESET} $name (> ${limit}s)"
			fail=$((fail + 1))
		elif [ $status -ne 0 ]; then
			echo "  ${RED}RTE${RESET} $name (exit $status, ${ms}ms)"
			fail=$((fail + 1))
		elif compare_output "$ans" "$got" "$eps"; then
			echo "  ${GREEN}OK${RESET}  $name (${ms}ms)"
		else
			echo "  ${RED}WA${RESET}  $name (${ms}ms)"
			diff <(tr -s ' \t\n' '\n' < "$ans") <(tr -s ' \t\n' '\n' < "$got") \
				| head -n 10 | sed 's/^/      /'
			fail=$((fail + 1))
		fi
	done <<< "$cases"
	rm -f "$got"

	if [ $fail -eq 0 ]; then
		echo "${GREEN}$id: $total/$total passed${RESET}"
		return 0
	fi
	echo "${RED}$id: $((total - fail))/$total passed${RESET}"
	return 1
}

cmd_test()
{
	local eps='' limit=2 opt
	OPTIND=1
	while getopts "e:t:" opt; do
		case $opt in
		e) eps=$OPTARG ;;
		t) limit=$OPTARG ;;
		*) die "usage: ./kt test [-e EPS] [-t SEC] [id...]" ;;
		esac
	done
	shift $((OPTIND - 1))

	local ids=("$@") f
	if [ ${#ids[@]} -eq 0 ]; then
		for f in "$ROOT"/*.c; do
			f=${f##*/}
			[ "$f" = template.c ] || ids+=("${f%.c}")
		done
	fi

	local bad=0 id
	for id in "${ids[@]}"; do
		id=${id%.c}
		test_one "$id" "$eps" "$limit" || bad=$((bad + 1))
	done
	[ $bad -eq 0 ]
}

case ${1:-} in
new) shift; cmd_new "$@" ;;
fetch) shift; cmd_fetch "$@" ;;
test) shift; cmd_test "$@" ;;
*) sed -n '2,14p' "$0" | sed 's/^# \{0,1\}//'; exit 2 ;;
esac
