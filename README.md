# kattis-c

My solutions to [Kattis](https://open.kattis.com) and [CSES](https://cses.fi/problemset/)
problems in C. One file per problem, named after its Kattis id.

## Workflow

```sh
./kt new <id>                 # <id>.c from template.c, fetches Kattis samples
./kt test <id>                # build into build/ and check every sample
./kt test                     # re-check every solution
./kt test -e 1e-6 <id>        # float answers within 1e-6
./kt new <name> https://cses.fi/problemset/task/<n>   # CSES problem
```

CSES has no sample download, so put its sample in `tests/<id>/1.in` and
`tests/<id>/1.ans`. Downloaded Kattis samples live in `.samples/` and are not tracked.

Verdicts: `OK`, `WA` (with a token diff), `RTE`, `TLE` (default limit 2 s, change with `-t`).
Builds use `gcc -O2 -std=gnu2x` (Kattis compiles C with `gcc -O2 -std=gnu23`).
