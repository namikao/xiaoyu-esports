package api

import (
	"database/sql"
	"fmt"
)

// 与 backend/service_api.py 的 SERVICE_SCHEMA / CHAT_ARCHIVE_SCHEMA 逐字一致，
// 保证 Go 版和 Python 版可以共用一个 211.db。
const svcSchema = `
CREATE TABLE IF NOT EXISTS service_agents (
    user_id INTEGER PRIMARY KEY,
    sort_order INTEGER NOT NULL DEFAULT 0,
    online INTEGER NOT NULL DEFAULT 1,
    created_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS service_threads (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER NOT NULL,
    agent_id INTEGER NOT NULL,
    last_message TEXT NOT NULL DEFAULT '',
    unread_user INTEGER NOT NULL DEFAULT 0,
    unread_agent INTEGER NOT NULL DEFAULT 0,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL,
    UNIQUE(user_id, agent_id)
);
CREATE TABLE IF NOT EXISTS service_messages (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    thread_id INTEGER NOT NULL,
    sender TEXT NOT NULL,
    body TEXT NOT NULL,
    created_at TEXT NOT NULL,
    kind TEXT NOT NULL DEFAULT 'text',
    media_url TEXT NOT NULL DEFAULT ''
);
CREATE INDEX IF NOT EXISTS idx_service_msg ON service_messages(thread_id, id);
`

const svcArchiveSchema = `
CREATE TABLE IF NOT EXISTS service_archives (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    thread_id INTEGER NOT NULL,
    s3_key TEXT NOT NULL,
    from_id INTEGER NOT NULL,
    to_id INTEGER NOT NULL,
    count INTEGER NOT NULL,
    created_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_service_archives ON service_archives(thread_id, to_id);
`

// initServiceTables 建表并补上后加的已读列，等价于 Python 的 _init_service_tables()。
func (s *Server) initServiceTables() error {
	if _, err := s.Store.DB.Exec(svcSchema); err != nil {
		return err
	}
	if _, err := s.Store.DB.Exec(svcArchiveSchema); err != nil {
		return err
	}
	for _, col := range []string{"read_user", "read_agent"} {
		if err := svcAddColumn(s.Store.DB, "service_messages", col, 1); err != nil {
			return err
		}
	}
	// 图片消息 / 撤回：老库用 ALTER 补列，列已存在时 PRAGMA 会拦住。
	if err := svcAddTextColumn(s.Store.DB, "service_messages", "kind", "text"); err != nil {
		return err
	}
	if err := svcAddTextColumn(s.Store.DB, "service_messages", "media_url", ""); err != nil {
		return err
	}
	for _, col := range []string{"read_user_upto", "read_agent_upto"} {
		if err := svcAddColumn(s.Store.DB, "service_threads", col, 0); err != nil {
			return err
		}
	}
	if err := svcAddColumn(s.Store.DB, "service_threads", "auto_replied_at", 0); err != nil {
		return err
	}
	return nil
}

// svcAddColumn 在列不存在时 ALTER TABLE 补列；表名列名都是代码里的常量。
func svcAddColumn(db *sql.DB, table, col string, def int) error {
	has, err := svcHasColumn(db, table, col)
	if err != nil || has {
		return err
	}
	_, err = db.Exec(fmt.Sprintf("ALTER TABLE %s ADD COLUMN %s INTEGER NOT NULL DEFAULT %d", table, col, def))
	return err
}

// svcAddTextColumn 与 svcAddColumn 同理，用于 TEXT 列；def 只来自代码常量。
func svcAddTextColumn(db *sql.DB, table, col, def string) error {
	has, err := svcHasColumn(db, table, col)
	if err != nil || has {
		return err
	}
	_, err = db.Exec(fmt.Sprintf("ALTER TABLE %s ADD COLUMN %s TEXT NOT NULL DEFAULT '%s'", table, col, def))
	return err
}

func svcHasColumn(db *sql.DB, table, col string) (bool, error) {
	rows, err := db.Query("PRAGMA table_info(" + table + ")")
	if err != nil {
		return false, err
	}
	defer rows.Close()
	for rows.Next() {
		var (
			cid, notnull, pk int
			name, typ        string
			dflt             sql.NullString
		)
		if err := rows.Scan(&cid, &name, &typ, &notnull, &dflt, &pk); err != nil {
			return false, err
		}
		if name == col {
			return true, nil
		}
	}
	return false, rows.Err()
}
