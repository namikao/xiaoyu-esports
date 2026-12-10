package console

import (
	"net/http"
	"net/http/httptest"
	"path/filepath"
	"strings"
	"testing"
)

func testServer(t *testing.T, dbPath, pass string) *Server {
	t.Helper()
	srv, err := New(Config{
		DBPath:      dbPath,
		StaticDir:   t.TempDir(),
		ConsoleUser: "xiaoyu",
		ConsolePass: pass,
	})
	if err != nil {
		t.Fatal(err)
	}
	return srv
}

func call(h http.Handler, method, path, body string, cookie *http.Cookie) *httptest.ResponseRecorder {
	var r *http.Request
	if body == "" {
		r = httptest.NewRequest(method, path, nil)
	} else {
		r = httptest.NewRequest(method, path, strings.NewReader(body))
	}
	if cookie != nil {
		r.AddCookie(cookie)
	}
	w := httptest.NewRecorder()
	h.ServeHTTP(w, r)
	return w
}

func TestPasswordHash(t *testing.T) {
	h := hashPassword("pa55word")
	if strings.Contains(h, "pa55word") {
		t.Fatal("hash 里不该有明文")
	}
	if !checkPassword("pa55word", h) {
		t.Fatal("正确密码应通过")
	}
	if checkPassword("pa55word2", h) {
		t.Fatal("错误密码不该通过")
	}
	if checkPassword("x", "garbage") {
		t.Fatal("坏格式不该通过")
	}
	if hashPassword("pa55word") == h {
		t.Fatal("每次应有随机 salt")
	}
}

func TestAccountChangeAndRestart(t *testing.T) {
	dbPath := filepath.Join(t.TempDir(), "console.db")
	srv := testServer(t, dbPath, "envpass")
	h := srv.Routes()

	// 1. env 密码登录成功，并自动写进库
	rec := call(h, "POST", "/api/admin/login", `{"username":"xiaoyu","password":"envpass"}`, nil)
	if rec.Code != http.StatusOK {
		t.Fatalf("env 登录失败: %d %s", rec.Code, rec.Body)
	}
	if srv.cfgGet(keyConsolePassHash) == "" {
		t.Fatal("登录成功后应把 env 密码落库")
	}
	if user := srv.accountUser(); user != "xiaoyu" {
		t.Fatalf("用户名 = %q", user)
	}
	oldCookie := rec.Result().Cookies()[0]

	rec = call(h, "GET", "/api/admin/account", "", oldCookie)
	if rec.Code != http.StatusOK || !strings.Contains(rec.Body.String(), `"xiaoyu"`) {
		t.Fatalf("GET account: %d %s", rec.Code, rec.Body)
	}

	// 2. 当前密码错 → 401
	rec = call(h, "PUT", "/api/admin/account", `{"current_password":"nope","new_password":"newpass1"}`, oldCookie)
	if rec.Code != http.StatusUnauthorized {
		t.Fatalf("当前密码错应 401，得到 %d", rec.Code)
	}

	// 3. 改用户名 + 密码
	rec = call(h, "PUT", "/api/admin/account", `{"current_password":"envpass","new_username":"boss","new_password":"newpass1"}`, oldCookie)
	if rec.Code != http.StatusOK || !strings.Contains(rec.Body.String(), `"relogin":true`) {
		t.Fatalf("改账号: %d %s", rec.Code, rec.Body)
	}

	// 4. 旧 cookie 立即失效
	if rec = call(h, "GET", "/api/admin/account", "", oldCookie); rec.Code != http.StatusUnauthorized {
		t.Fatalf("改密码后旧 cookie 应 401，得到 %d", rec.Code)
	}

	// 5. 旧密码 / 旧用户名都不行，新密码可以
	if rec = call(h, "POST", "/api/admin/login", `{"username":"boss","password":"envpass"}`, nil); rec.Code != http.StatusUnauthorized {
		t.Fatalf("旧密码应 401，得到 %d", rec.Code)
	}
	if rec = call(h, "POST", "/api/admin/login", `{"username":"xiaoyu","password":"newpass1"}`, nil); rec.Code != http.StatusUnauthorized {
		t.Fatalf("旧用户名应 401，得到 %d", rec.Code)
	}
	rec = call(h, "POST", "/api/admin/login", `{"username":"boss","password":"newpass1"}`, nil)
	if rec.Code != http.StatusOK {
		t.Fatalf("新密码登录失败: %d %s", rec.Code, rec.Body)
	}
	newCookie := rec.Result().Cookies()[0]

	// 6. 重启：换进程、同库，新密码和签名 cookie 都还在
	srv.db.Close()
	srv2 := testServer(t, dbPath, "envpass")
	defer srv2.db.Close()
	h2 := srv2.Routes()
	if rec = call(h2, "POST", "/api/admin/login", `{"username":"boss","password":"newpass1"}`, nil); rec.Code != http.StatusOK {
		t.Fatalf("重启后新密码登录失败: %d %s", rec.Code, rec.Body)
	}
	if rec = call(h2, "POST", "/api/admin/login", `{"username":"boss","password":"envpass"}`, nil); rec.Code != http.StatusUnauthorized {
		t.Fatalf("重启后旧 env 密码应 401，得到 %d", rec.Code)
	}
	if rec = call(h2, "GET", "/api/admin/account", "", newCookie); rec.Code != http.StatusOK {
		t.Fatalf("重启后签名 cookie 应仍有效，得到 %d", rec.Code)
	}
	if rec = call(h2, "GET", "/api/admin/account", "", oldCookie); rec.Code != http.StatusUnauthorized {
		t.Fatalf("重启后旧 cookie 仍应 401，得到 %d", rec.Code)
	}
}

func TestAccountRequiresAuth(t *testing.T) {
	srv := testServer(t, filepath.Join(t.TempDir(), "c.db"), "envpass")
	defer srv.db.Close()
	h := srv.Routes()
	if rec := call(h, "GET", "/api/admin/account", "", nil); rec.Code != http.StatusUnauthorized {
		t.Fatalf("未登录 GET account 应 401，得到 %d", rec.Code)
	}
	// 用户名单独改不踢会话
	rec := call(h, "POST", "/api/admin/login", `{"password":"envpass"}`, nil)
	cookie := rec.Result().Cookies()[0]
	rec = call(h, "PUT", "/api/admin/account", `{"current_password":"envpass","new_username":"xiaoyu2"}`, cookie)
	if rec.Code != http.StatusOK || !strings.Contains(rec.Body.String(), `"relogin":false`) {
		t.Fatalf("改用户名: %d %s", rec.Code, rec.Body)
	}
	if rec = call(h, "GET", "/api/admin/account", "", cookie); rec.Code != http.StatusOK {
		t.Fatalf("只改用户名不该踢掉会话，得到 %d", rec.Code)
	}
}
