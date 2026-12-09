package db

import (
	"path/filepath"
	"testing"
)

// 老库补列必须幂等：同一个文件连续 Open 两次不能报 duplicate column。
func TestOpenTwice(t *testing.T) {
	path := filepath.Join(t.TempDir(), "test.db")
	s, err := Open(path)
	if err != nil {
		t.Fatalf("first open: %v", err)
	}
	s.DB.Close()
	s, err = Open(path)
	if err != nil {
		t.Fatalf("second open: %v", err)
	}
	defer s.DB.Close()
	var n int
	if err := s.DB.QueryRow(`SELECT COUNT(*) FROM pragma_table_info('users') WHERE name='last_seen_at'`).Scan(&n); err != nil {
		t.Fatal(err)
	}
	if n != 1 {
		t.Fatalf("users.last_seen_at count = %d, want 1", n)
	}
}
