package console

import (
	"bytes"
	"encoding/base64"
	"strings"
	"testing"
	"time"
)

func TestSessionTokenSurvivesRestart(t *testing.T) {
	now := time.Unix(1_700_000_000, 0)
	tok := newSessionStore([]byte("s3cret"), sessionTTL).issue(now, "v1")

	if !newSessionStore([]byte("s3cret"), sessionTTL).valid(tok, now, "v1") {
		t.Fatal("同一 secret 的新进程（模拟重启）应认旧 token")
	}
	if newSessionStore([]byte("other"), sessionTTL).valid(tok, now, "v1") {
		t.Fatal("换了 secret 不该认旧 token")
	}
	if newSessionStore([]byte("s3cret"), sessionTTL).valid(tok, now, "v2") {
		t.Fatal("换了会话版本（改过密码）不该认旧 token")
	}
	if newSessionStore([]byte("s3cret"), sessionTTL).valid(tok, now.Add(sessionTTL), "v1") {
		t.Fatal("过期 token 不该通过")
	}
}

func TestSessionTokenTampered(t *testing.T) {
	st := newSessionStore([]byte("s3cret"), sessionTTL)
	now := time.Unix(1_700_000_000, 0)
	tok := st.issue(now, "v1")

	// 签名改一个字节
	b := []byte(tok)
	i := strings.LastIndexByte(tok, '.')
	if b[i+1] == 'A' {
		b[i+1] = 'B'
	} else {
		b[i+1] = 'A'
	}
	if st.valid(string(b), now, "v1") {
		t.Fatal("签名被改过不该通过")
	}

	// exp 改掉但签名没跟着变
	expPart, sigPart, _ := strings.Cut(tok, ".")
	raw, err := base64.RawURLEncoding.DecodeString(expPart)
	if err != nil {
		t.Fatal(err)
	}
	forged := base64.RawURLEncoding.EncodeToString([]byte(string(raw)+"9")) + "." + sigPart
	if st.valid(forged, now, "v1") {
		t.Fatal("篡改过期时间不该通过")
	}

	for _, bad := range []string{"", ".", "abc", "a.b", expPart, ".sig"} {
		if st.valid(bad, now, "v1") {
			t.Fatalf("畸形 token %q 不该通过", bad)
		}
	}
}

func TestSessionLogout(t *testing.T) {
	st := newSessionStore([]byte("s3cret"), sessionTTL)
	now := time.Now()
	tok := st.issue(now, "v1")
	if !st.valid(tok, now, "v1") {
		t.Fatal("刚签发就无效")
	}
	st.del(tok, "v1")
	if st.valid(tok, now, "v1") {
		t.Fatal("logout 后不该通过")
	}
}

func TestSessionSecretDerivation(t *testing.T) {
	a := sessionSecret(Config{ConsolePass: "pass"}, "")
	if !bytes.Equal(a, sessionSecret(Config{ConsolePass: "pass"}, "")) {
		t.Fatal("同一 CONSOLE_PASS 派生出的 secret 应稳定")
	}
	if bytes.Equal(a, sessionSecret(Config{ConsolePass: "pass2"}, "")) {
		t.Fatal("不同 CONSOLE_PASS 不该派生出同一 secret")
	}
	if got := string(sessionSecret(Config{ConsoleSecret: "env"}, "hash")); got != "env" {
		t.Fatalf("CONSOLE_SECRET 应优先，得到 %q", got)
	}
	if !bytes.Equal(sessionSecret(Config{ConsolePass: "pass"}, "hash"), a) {
		t.Fatal("有 env 密码时 secret 应由 env 派生，不能用库里的 hash（否则登录落库后重启就掉登录）")
	}
	if !bytes.Equal(sessionSecret(Config{}, "hash"), sessionSecret(Config{}, "hash")) {
		t.Fatal("env 没密码时，secret 应只由库里的 hash 派生且稳定")
	}
}
