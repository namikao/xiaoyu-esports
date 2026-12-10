package lanzou

import "testing"

// 2026-12-10 线上分享页的真实结构：t/k 的变量名每次随机，data 里按名字引用。
const realShareHTML = `<div id="save"><a href="https://api.ilanzou.com/unproved/pd/url?id=14350462">一键转存</a></div>
<script type="text/javascript">
	var pgs = 0;
	var ib4fit = '1796891070';
	var _h2rkm = '8fff0b7062bcabcfd0f564a2bc22d170';
	var gid = 'other';
	$(function(){
		$.ajax({ url : '/filemoreajax.php?file=14350462', type: 'post',
			data : { 'lx':2, 'fid':14350462, 'uid':'3738339',
				'puid':'ATIHZ1k3VTlWM1QxBWgCLloxDjwCZAA0VmkEOwFtUGVVYlUyCXkPaQBmAWUAYlNiAW1XYlc_b',
				'pg':pgs, 'rep':'0', 't':ib4fit, 'k':_h2rkm, 'up':1, 'vip':0, 'webfoldersign':'' },
			dataType : 'json' });
	});
</script>`

func TestParseShareParamsRandomVarNames(t *testing.T) {
	p := parseShareParams(realShareHTML)
	want := shareParams{
		Fid:  "14350462",
		Uid:  "3738339",
		Puid: "ATIHZ1k3VTlWM1QxBWgCLloxDjwCZAA0VmkEOwFtUGVVYlUyCXkPaQBmAWUAYlNiAW1XYlc_b",
		T:    "1796891070",
		K:    "8fff0b7062bcabcfd0f564a2bc22d170",
	}
	if p != want {
		t.Fatalf("解析结果 %+v, 期望 %+v", p, want)
	}
}

// 蓝奏改回固定变量名时，兜底还要能用。
func TestParseShareParamsFallbackNames(t *testing.T) {
	const html = `<script>
	var iay01h = '1796881287';
	var _gwc3a = '2fbdeae6b328c224cd76c07f43ee55e0';
	var pgs = 1;
</script>`
	p := parseShareParams(html)
	if p.T != "1796881287" || p.K != "2fbdeae6b328c224cd76c07f43ee55e0" {
		t.Fatalf("兜底没生效: %+v", p)
	}
}

func TestShareParamsMissing(t *testing.T) {
	if got := (shareParams{}).missing(); got != "fid/uid/puid/t/k" {
		t.Fatalf("missing() = %q", got)
	}
	if got := (shareParams{Fid: "1", K: "x"}).missing(); got != "uid/puid/t" {
		t.Fatalf("missing() = %q", got)
	}
}
