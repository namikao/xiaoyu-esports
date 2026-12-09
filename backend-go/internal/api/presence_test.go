package api

import "testing"

func TestOnlineAt(t *testing.T) {
	const now = 1_800_000_000
	cases := []struct {
		lastSeen int64
		want     bool
	}{
		{0, false},          // App 上报了 offline
		{now, true},         // 刚心跳
		{now - 89, true},    // 窗口内
		{now - 90, false},   // 刚好超时
		{now - 3600, false}, // 一小时前
		{now + 5, true},     // 轻微时钟偏差不误判离线
	}
	for _, c := range cases {
		if got := onlineAt(c.lastSeen, now); got != c.want {
			t.Errorf("onlineAt(%d, %d) = %v, want %v", c.lastSeen, now, got, c.want)
		}
	}
}
