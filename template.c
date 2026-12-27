/* PROBLEM_ID - PROBLEM_URL */
#define _POSIX_C_SOURCE 200809L
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

/* Fast signed integer reader for large inputs; returns 0 on EOF. */
static int read_int(long long *out)
{
	int c = getchar_unlocked();
	int neg = 0;
	long long v = 0;

	while (c != '-' && (c < '0' || c > '9')) {
		if (c == EOF)
			return 0;
		c = getchar_unlocked();
	}
	if (c == '-') {
		neg = 1;
		c = getchar_unlocked();
	}
	for (; c >= '0' && c <= '9'; c = getchar_unlocked())
		v = v * 10 + (c - '0');
	*out = neg ? -v : v;
	return 1;
}

int main(void)
{
	long long n;

	if (!read_int(&n))
		return 0;

	return 0;
}
