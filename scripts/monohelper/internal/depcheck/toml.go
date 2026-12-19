package depcheck

import (
	"errors"
	"fmt"
	"strconv"
	"strings"
	"unicode/utf8"
)

// parseTOML reads the TOML that mods.toml files use: tables, arrays of tables, dotted and quoted
// keys, all four kinds of string, numbers, booleans, arrays and inline tables. Dates and other
// bare values come back as strings.
func parseTOML(src string) (map[string]any, error) {
	p := &tomlParser{s: strings.TrimPrefix(src, "\uFEFF")}
	root := map[string]any{}
	current := root
	for {
		p.skipBlank()
		if p.eof() {
			return root, nil
		}
		if p.peek() == '[' {
			array := strings.HasPrefix(p.rest(), "[[")
			p.i += 1 + btoi(array)
			p.skipSpace()
			keys, err := p.keys()
			if err != nil {
				return nil, err
			}
			p.skipSpace()
			closing := "]"
			if array {
				closing = "]]"
			}
			if !p.consume(closing) {
				return nil, p.errorf("expected %q", closing)
			}
			if current, err = tableAt(root, keys, array); err != nil {
				return nil, p.errorf("%v", err)
			}
		} else {
			keys, err := p.keys()
			if err != nil {
				return nil, err
			}
			p.skipSpace()
			if !p.consume("=") {
				return nil, p.errorf("expected '=' after %s", strings.Join(keys, "."))
			}
			p.skipSpace()
			value, err := p.value()
			if err != nil {
				return nil, err
			}
			if err := setKey(current, keys, value); err != nil {
				return nil, p.errorf("%v", err)
			}
		}
		if err := p.endLine(); err != nil {
			return nil, err
		}
	}
}

func btoi(b bool) int {
	if b {
		return 1
	}
	return 0
}

// tableAt finds or makes the table a header names; for an array of tables it appends a new one.
func tableAt(root map[string]any, keys []string, array bool) (map[string]any, error) {
	m := root
	for _, k := range keys[:len(keys)-1] {
		switch v := m[k].(type) {
		case nil:
			next := map[string]any{}
			m[k], m = next, next
		case map[string]any:
			m = v
		case []map[string]any:
			m = v[len(v)-1]
		default:
			return nil, fmt.Errorf("%s is not a table", k)
		}
	}
	last := keys[len(keys)-1]
	if array {
		list, ok := m[last].([]map[string]any)
		if !ok && m[last] != nil {
			return nil, fmt.Errorf("%s is not an array of tables", last)
		}
		table := map[string]any{}
		m[last] = append(list, table)
		return table, nil
	}
	switch v := m[last].(type) {
	case nil:
		table := map[string]any{}
		m[last] = table
		return table, nil
	case map[string]any:
		return v, nil
	}
	return nil, fmt.Errorf("%s is not a table", last)
}

func setKey(m map[string]any, keys []string, value any) error {
	for _, k := range keys[:len(keys)-1] {
		switch v := m[k].(type) {
		case nil:
			next := map[string]any{}
			m[k], m = next, next
		case map[string]any:
			m = v
		default:
			return fmt.Errorf("%s is not a table", k)
		}
	}
	m[keys[len(keys)-1]] = value
	return nil
}

type tomlParser struct {
	s string
	i int
}

func (p *tomlParser) eof() bool    { return p.i >= len(p.s) }
func (p *tomlParser) peek() byte   { return p.s[p.i] }
func (p *tomlParser) rest() string { return p.s[p.i:] }
func (p *tomlParser) line() int    { return 1 + strings.Count(p.s[:min(p.i, len(p.s))], "\n") }
func (p *tomlParser) errorf(format string, args ...any) error {
	return fmt.Errorf("line %d: %s", p.line(), fmt.Sprintf(format, args...))
}

func (p *tomlParser) consume(token string) bool {
	if strings.HasPrefix(p.rest(), token) {
		p.i += len(token)
		return true
	}
	return false
}

func (p *tomlParser) skipSpace() {
	for !p.eof() && (p.peek() == ' ' || p.peek() == '\t') {
		p.i++
	}
}

func (p *tomlParser) skipComment() {
	if !p.eof() && p.peek() == '#' {
		for !p.eof() && p.peek() != '\n' {
			p.i++
		}
	}
}

// skipBlank skips whitespace, newlines and comments.
func (p *tomlParser) skipBlank() {
	for !p.eof() {
		switch p.peek() {
		case ' ', '\t', '\r', '\n':
			p.i++
		case '#':
			p.skipComment()
		default:
			return
		}
	}
}

func (p *tomlParser) endLine() error {
	p.skipSpace()
	p.skipComment()
	if p.eof() {
		return nil
	}
	if p.consume("\r\n") || p.consume("\n") {
		return nil
	}
	return p.errorf("unexpected %q after a value", p.peek())
}

func (p *tomlParser) keys() ([]string, error) {
	var keys []string
	for {
		key, err := p.key()
		if err != nil {
			return nil, err
		}
		keys = append(keys, key)
		p.skipSpace()
		if p.eof() || p.peek() != '.' {
			return keys, nil
		}
		p.i++
		p.skipSpace()
	}
}

func (p *tomlParser) key() (string, error) {
	if p.eof() {
		return "", p.errorf("expected a key")
	}
	switch p.peek() {
	case '"':
		return p.basicString()
	case '\'':
		return p.literalString()
	}
	start := p.i
	for !p.eof() {
		c := p.peek()
		if c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '_' || c == '-' {
			p.i++
			continue
		}
		break
	}
	if p.i == start {
		return "", p.errorf("expected a key, found %q", p.peek())
	}
	return p.s[start:p.i], nil
}

func (p *tomlParser) value() (any, error) {
	if p.eof() {
		return nil, p.errorf("expected a value")
	}
	switch {
	case strings.HasPrefix(p.rest(), `"""`):
		return p.multilineBasic()
	case strings.HasPrefix(p.rest(), `'''`):
		return p.multilineLiteral()
	case p.peek() == '"':
		return p.basicString()
	case p.peek() == '\'':
		return p.literalString()
	case p.peek() == '[':
		return p.array()
	case p.peek() == '{':
		return p.inlineTable()
	}
	start := p.i
	for !p.eof() && !strings.ContainsRune(",]}# \t\r\n", rune(p.peek())) {
		p.i++
	}
	// A date may be followed by a space and a time: 1979-05-27 07:32:00.
	if date := p.s[start:p.i]; len(date) == 10 && date[4] == '-' && date[7] == '-' &&
		p.i+1 < len(p.s) && p.s[p.i] == ' ' && isDigit(p.s[p.i+1]) {
		p.i++
		for !p.eof() && !strings.ContainsRune(",]}# \t\r\n", rune(p.peek())) {
			p.i++
		}
	}
	token := p.s[start:p.i]
	switch token {
	case "":
		return nil, p.errorf("expected a value")
	case "true":
		return true, nil
	case "false":
		return false, nil
	}
	plain := strings.ReplaceAll(token, "_", "")
	if n, err := strconv.ParseInt(plain, 0, 64); err == nil {
		return n, nil
	}
	if f, err := strconv.ParseFloat(plain, 64); err == nil {
		return f, nil
	}
	return token, nil
}

func (p *tomlParser) array() (any, error) {
	p.i++ // [
	var items []any
	for {
		p.skipBlank()
		if p.eof() {
			return nil, p.errorf("unterminated array")
		}
		if p.consume("]") {
			return items, nil
		}
		v, err := p.value()
		if err != nil {
			return nil, err
		}
		items = append(items, v)
		p.skipBlank()
		if p.consume(",") {
			continue
		}
		if p.consume("]") {
			return items, nil
		}
		return nil, p.errorf("expected ',' or ']' in an array")
	}
}

func (p *tomlParser) inlineTable() (any, error) {
	p.i++ // {
	table := map[string]any{}
	for {
		p.skipBlank()
		if p.eof() {
			return nil, p.errorf("unterminated inline table")
		}
		if p.consume("}") {
			return table, nil
		}
		keys, err := p.keys()
		if err != nil {
			return nil, err
		}
		p.skipSpace()
		if !p.consume("=") {
			return nil, p.errorf("expected '=' in an inline table")
		}
		p.skipSpace()
		v, err := p.value()
		if err != nil {
			return nil, err
		}
		if err := setKey(table, keys, v); err != nil {
			return nil, p.errorf("%v", err)
		}
		p.skipBlank()
		if p.consume(",") {
			continue
		}
		if p.consume("}") {
			return table, nil
		}
		return nil, p.errorf("expected ',' or '}' in an inline table")
	}
}

func (p *tomlParser) literalString() (string, error) {
	p.i++ // '
	end := strings.IndexAny(p.rest(), "'\n")
	if end < 0 || p.s[p.i+end] != '\'' {
		return "", p.errorf("unterminated literal string")
	}
	s := p.s[p.i : p.i+end]
	p.i += end + 1
	return s, nil
}

func (p *tomlParser) multilineLiteral() (string, error) {
	p.i += 3
	end := strings.Index(p.rest(), `'''`)
	if end < 0 {
		return "", p.errorf("unterminated multi-line literal string")
	}
	// Up to two quotes may sit right before the closing delimiter.
	for end+3 < len(p.rest()) && p.rest()[end+3] == '\'' {
		end++
	}
	s := p.s[p.i : p.i+end]
	p.i += end + 3
	return strings.TrimPrefix(strings.TrimPrefix(s, "\r"), "\n"), nil
}

func (p *tomlParser) basicString() (string, error) {
	p.i++ // "
	var b strings.Builder
	for {
		if p.eof() || p.peek() == '\n' {
			return "", p.errorf("unterminated string")
		}
		c := p.peek()
		if c == '"' {
			p.i++
			return b.String(), nil
		}
		if c == '\\' {
			if err := p.escape(&b); err != nil {
				return "", err
			}
			continue
		}
		b.WriteByte(c)
		p.i++
	}
}

func (p *tomlParser) multilineBasic() (string, error) {
	p.i += 3
	_ = p.consume("\r\n") || p.consume("\n") // a newline right after the delimiter is dropped
	var b strings.Builder
	for {
		if p.eof() {
			return "", p.errorf("unterminated multi-line string")
		}
		if strings.HasPrefix(p.rest(), `"""`) {
			// Up to two quotes may sit right before the closing delimiter.
			extra := 0
			for extra < 2 && strings.HasPrefix(p.rest()[3+extra:], `"`) {
				extra++
			}
			b.WriteString(strings.Repeat(`"`, extra))
			p.i += 3 + extra
			return b.String(), nil
		}
		c := p.peek()
		if c == '\\' {
			// A backslash at the end of a line trims the newline and the whitespace after it.
			j := p.i + 1
			for j < len(p.s) && (p.s[j] == ' ' || p.s[j] == '\t') {
				j++
			}
			if j < len(p.s) && (p.s[j] == '\n' || p.s[j] == '\r') {
				p.i = j
				for !p.eof() && strings.ContainsRune(" \t\r\n", rune(p.peek())) {
					p.i++
				}
				continue
			}
			if err := p.escape(&b); err != nil {
				return "", err
			}
			continue
		}
		b.WriteByte(c)
		p.i++
	}
}

var errEscape = errors.New("bad escape")

func (p *tomlParser) escape(b *strings.Builder) error {
	if p.i+1 >= len(p.s) {
		return p.errorf("%v", errEscape)
	}
	c := p.s[p.i+1]
	p.i += 2
	switch c {
	case 'b':
		b.WriteByte('\b')
	case 't':
		b.WriteByte('\t')
	case 'n':
		b.WriteByte('\n')
	case 'f':
		b.WriteByte('\f')
	case 'r':
		b.WriteByte('\r')
	case 'e':
		b.WriteByte(0x1b)
	case '"', '\\':
		b.WriteByte(c)
	case 'u', 'U':
		n := 4
		if c == 'U' {
			n = 8
		}
		if p.i+n > len(p.s) {
			return p.errorf("%v", errEscape)
		}
		r, err := strconv.ParseUint(p.s[p.i:p.i+n], 16, 32)
		if err != nil || !utf8.ValidRune(rune(r)) {
			return p.errorf("%v", errEscape)
		}
		b.WriteRune(rune(r))
		p.i += n
	default:
		return p.errorf("%v \\%c", errEscape, c)
	}
	return nil
}
