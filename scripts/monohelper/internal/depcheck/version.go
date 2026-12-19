package depcheck

import (
	"encoding/json"
	"fmt"
	"strconv"
	"strings"
)

// versionRange is a dependency's version requirement. match says whether version meets it, and
// known is false when that can't be told: then the check takes the requirement as met.
type versionRange interface {
	match(version string) (ok, known bool)
	String() string
}

type anyVersion struct{}

func (anyVersion) match(string) (bool, bool) { return true, true }
func (anyVersion) String() string            { return "any version" }

// semver is Fabric Loader's SemanticVersion: numeric components, then an optional pre-release.
// Build metadata (+...) never counts in a comparison.
type semver struct {
	parts []int
	pre   []string // nil without a pre-release
	// wild is how many leading parts a predicate's x-wildcard keeps: 1.20.x has wild 2.
	wild int
}

func parseSemver(s string, wildcards bool) (semver, error) {
	s, _, _ = strings.Cut(s, "+")
	core, pre, hasPre := strings.Cut(s, "-")
	var v semver
	if hasPre {
		v.pre = strings.Split(pre, ".")
	}
	v.wild = -1
	for i, part := range strings.Split(core, ".") {
		if wildcards && (part == "x" || part == "X" || part == "*") {
			if v.wild < 0 {
				v.wild = i
			}
			v.parts = append(v.parts, 0)
			continue
		}
		if v.wild >= 0 {
			return semver{}, fmt.Errorf("%q: a wildcard must end the version", s)
		}
		n, err := strconv.Atoi(part)
		if err != nil || n < 0 {
			return semver{}, fmt.Errorf("%q is not a semantic version", s)
		}
		v.parts = append(v.parts, n)
	}
	return v, nil
}

func (v semver) part(i int) int {
	if i < len(v.parts) {
		return v.parts[i]
	}
	return 0
}

func compareSemver(a, b semver) int {
	for i := range max(len(a.parts), len(b.parts)) {
		if d := a.part(i) - b.part(i); d != 0 {
			return sign(d)
		}
	}
	switch {
	case a.pre == nil && b.pre == nil:
		return 0
	case a.pre == nil:
		return 1
	case b.pre == nil:
		return -1
	}
	for i := range min(len(a.pre), len(b.pre)) {
		x, xerr := strconv.Atoi(a.pre[i])
		y, yerr := strconv.Atoi(b.pre[i])
		switch {
		case xerr == nil && yerr == nil:
			if x != y {
				return sign(x - y)
			}
		case xerr == nil:
			return -1
		case yerr == nil:
			return 1
		default:
			if c := strings.Compare(a.pre[i], b.pre[i]); c != 0 {
				return c
			}
		}
	}
	return sign(len(a.pre) - len(b.pre))
}

func sign(n int) int {
	switch {
	case n < 0:
		return -1
	case n > 0:
		return 1
	}
	return 0
}

// fabricRange is a fabric.mod.json dependency value: any of its strings may match, and a string
// matches when all of its space-separated predicates do.
type fabricRange struct {
	raw          string
	alternatives [][]fabricPredicate
}

type fabricPredicate struct {
	op string
	v  semver
	// literal is the predicate as written, for versions that aren't semantic.
	literal string
	any     bool
	bad     bool
}

func parseFabricRange(raw json.RawMessage) (versionRange, error) {
	var list []string
	var one string
	if err := json.Unmarshal(raw, &one); err == nil {
		list = []string{one}
	} else if err := json.Unmarshal(raw, &list); err != nil {
		return nil, fmt.Errorf("a dependency must be a string or a list of strings: %s", raw)
	}
	r := fabricRange{raw: strings.Join(list, " || ")}
	for _, s := range list {
		var predicates []fabricPredicate
		for _, term := range strings.Fields(s) {
			predicates = append(predicates, parseFabricPredicate(term))
		}
		if len(predicates) == 0 {
			predicates = []fabricPredicate{{any: true}}
		}
		r.alternatives = append(r.alternatives, predicates)
	}
	if len(r.alternatives) == 0 {
		// An empty list matches nothing in Fabric; leave that to the game.
		return anyVersion{}, nil
	}
	return r, nil
}

func parseFabricPredicate(term string) fabricPredicate {
	if term == "*" {
		return fabricPredicate{any: true}
	}
	op := ""
	for _, candidate := range []string{">=", "<=", ">", "<", "=", "~", "^"} {
		if strings.HasPrefix(term, candidate) {
			op = candidate
			break
		}
	}
	text := term[len(op):]
	if op == "" {
		op = "="
	}
	v, err := parseSemver(text, true)
	return fabricPredicate{op: op, v: v, literal: text, bad: err != nil}
}

func (r fabricRange) String() string { return r.raw }

func (r fabricRange) match(version string) (bool, bool) {
	v, err := parseSemver(version, false)
	semantic := err == nil
	known := true
	for _, predicates := range r.alternatives {
		all, allKnown := true, true
		for _, p := range predicates {
			ok, k := p.test(version, v, semantic)
			if !k {
				allKnown = false
			} else if !ok {
				all = false
			}
		}
		if all && allKnown {
			return true, true
		}
		if all && !allKnown {
			known = false
		}
	}
	if !known {
		return true, false
	}
	return false, true
}

func (p fabricPredicate) test(version string, v semver, semantic bool) (ok, known bool) {
	switch {
	case p.any:
		return true, true
	case !semantic || p.bad:
		// Fabric compares versions that aren't semantic only for equality.
		if p.op == "=" && version == p.literal {
			return true, true
		}
		return true, false
	}
	if p.v.wild >= 0 {
		// 1.20.x: the parts before the wildcard must match.
		for i := range p.v.wild {
			if v.part(i) != p.v.part(i) {
				return false, true
			}
		}
		if p.op == "=" {
			return true, true
		}
	}
	c := compareSemver(v, p.v)
	switch p.op {
	case "=":
		return c == 0, true
	case ">=":
		return c >= 0, true
	case "<=":
		return c <= 0, true
	case ">":
		return c > 0, true
	case "<":
		return c < 0, true
	case "~":
		return c >= 0 && v.part(0) == p.v.part(0) && v.part(1) == p.v.part(1), true
	case "^":
		return c >= 0 && v.part(0) == p.v.part(0), true
	}
	return true, false
}

// mavenRange is a mods.toml versionRange: Maven's range syntax, where a bare version or an
// empty or "*" range allows any version.
type mavenRange struct {
	raw   string
	spans []mavenSpan
}

type mavenSpan struct {
	lo, hi         string // empty means unbounded
	loIncl, hiIncl bool
}

func parseMavenRange(spec string) (versionRange, error) {
	spec = strings.TrimSpace(spec)
	if spec == "" || spec == "*" || !strings.ContainsAny(spec[:1], "[(") {
		return anyVersion{}, nil
	}
	r := mavenRange{raw: spec}
	rest := spec
	for rest != "" {
		if !strings.ContainsAny(rest[:1], "[(") {
			return nil, fmt.Errorf("bad version range %q", spec)
		}
		end := strings.IndexAny(rest, "])")
		if end < 0 {
			return nil, fmt.Errorf("bad version range %q", spec)
		}
		inner := rest[1:end]
		span := mavenSpan{loIncl: rest[0] == '[', hiIncl: rest[end] == ']'}
		if lo, hi, isRange := strings.Cut(inner, ","); isRange {
			span.lo, span.hi = strings.TrimSpace(lo), strings.TrimSpace(hi)
		} else {
			// [1.0] is exactly 1.0.
			if !span.loIncl || !span.hiIncl {
				return nil, fmt.Errorf("bad version range %q", spec)
			}
			span.lo = strings.TrimSpace(inner)
			span.hi = span.lo
		}
		r.spans = append(r.spans, span)
		rest = strings.TrimSpace(rest[end+1:])
		rest = strings.TrimSpace(strings.TrimPrefix(rest, ","))
	}
	return r, nil
}

func (r mavenRange) String() string { return r.raw }

func (r mavenRange) match(version string) (bool, bool) {
	if version == "" {
		return true, false
	}
	for _, s := range r.spans {
		if s.lo != "" {
			c := compareMaven(version, s.lo)
			if c < 0 || c == 0 && !s.loIncl {
				continue
			}
		}
		if s.hi != "" {
			c := compareMaven(version, s.hi)
			if c > 0 || c == 0 && !s.hiIncl {
				continue
			}
		}
		return true, true
	}
	return false, true
}

// mavenItem is one piece of a Maven version: a number, or a qualifier such as beta or rc.
type mavenItem struct {
	number    int
	isNumber  bool
	qualifier string
}

var qualifierRank = map[string]int{
	"alpha": 0, "a": 0, "beta": 1, "b": 1, "milestone": 2, "m": 2, "rc": 3, "cr": 3,
	"snapshot": 4, "": 5, "ga": 5, "final": 5, "release": 5, "sp": 6,
}

// qualifierKey orders qualifiers as Maven's ComparableVersion does; unknown ones sort after sp.
func qualifierKey(q string) string {
	if rank, ok := qualifierRank[q]; ok {
		return strconv.Itoa(rank)
	}
	return "7-" + q
}

func mavenItems(v string) []mavenItem {
	v = strings.ToLower(v)
	var items []mavenItem
	flush := func(token string) {
		if token == "" {
			return
		}
		if n, err := strconv.Atoi(token); err == nil {
			items = append(items, mavenItem{number: n, isNumber: true})
		} else {
			items = append(items, mavenItem{qualifier: token})
		}
	}
	start := 0
	for i := 0; i < len(v); i++ {
		c := v[i]
		if c == '.' || c == '-' || c == '_' || c == '+' {
			flush(v[start:i])
			start = i + 1
			continue
		}
		if i > start && isDigit(c) != isDigit(v[i-1]) {
			flush(v[start:i])
			start = i
		}
	}
	flush(v[start:])
	// 1.0.0 equals 1: trailing zeros and release qualifiers don't count.
	for len(items) > 0 {
		last := items[len(items)-1]
		if last.isNumber && last.number == 0 || !last.isNumber && qualifierKey(last.qualifier) == "5" {
			items = items[:len(items)-1]
			continue
		}
		break
	}
	return items
}

func isDigit(c byte) bool { return c >= '0' && c <= '9' }

func compareMaven(a, b string) int {
	x, y := mavenItems(a), mavenItems(b)
	for i := range max(len(x), len(y)) {
		if c := compareItem(x, y, i); c != 0 {
			return c
		}
	}
	return 0
}

// compareItem compares the i-th items, where a missing item is 0 against a number and a release
// against a qualifier: 1.0-beta sorts before 1.0, and 1.0.1 after it.
func compareItem(x, y []mavenItem, i int) int {
	var a, b *mavenItem
	if i < len(x) {
		a = &x[i]
	}
	if i < len(y) {
		b = &y[i]
	}
	switch {
	case a == nil:
		return -compareItem(y, x, i)
	case b == nil:
		if a.isNumber {
			return sign(a.number)
		}
		return strings.Compare(qualifierKey(a.qualifier), "5")
	case a.isNumber && b.isNumber:
		return sign(a.number - b.number)
	case a.isNumber:
		return 1
	case b.isNumber:
		return -1
	}
	return strings.Compare(qualifierKey(a.qualifier), qualifierKey(b.qualifier))
}
