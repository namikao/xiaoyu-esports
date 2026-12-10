package lanzou

import (
	"fmt"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
)

// 分享页里 filemoreajax 需要的参数（摘自真实页面）。
const shareHTML = `<div id="save"><a href="https://api.ilanzou.com/unproved/pd/url?id=14350462">一键转存</a></div>
<script>
	var iay01h = '1796881287';
	var _gwc3a = '2fbdeae6b328c224cd76c07f43ee55e0';
	$.ajax({ url : '/filemoreajax.php?file=14350462', data : { 'lx':2,'fid':14350462,'uid':'3738339','puid':'AjFaOgt1','pg':pgs }});
</script>`

func TestParseShareParams(t *testing.T) {
	p := parseShareParams(shareHTML)
	want := shareParams{Fid: "14350462", Uid: "3738339", Puid: "AjFaOgt1", T: "1796881287",
		K: "2fbdeae6b328c224cd76c07f43ee55e0"}
	if p != want {
		t.Fatalf("解析结果 %+v, 期望 %+v", p, want)
	}
	if got := parseShareParams("<html>没有参数</html>"); got.Fid != "" {
		t.Fatalf("空页面不该解析出 fid: %+v", got)
	}
}

func TestParseSize(t *testing.T) {
	cases := map[string]int64{
		"167.8 M": 175951052, "1.5 G": 1610612736, "900 K": 921600, "": 0, "abc": 0,
	}
	for in, want := range cases {
		if got := ParseSize(in); got != want {
			t.Fatalf("ParseSize(%q) = %d, 期望 %d", in, got, want)
		}
	}
}

// 整条链路：分享页 → filemoreajax → 文件页 → /tp → 节点验证页 → ajax 换直链。
func TestListAndDirect(t *testing.T) {
	var srv *httptest.Server
	srv = httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch {
		case r.URL.Path == "/b00oeee4pc":
			fmt.Fprint(w, shareHTML)
		case r.URL.Path == "/filemoreajax.php":
			if r.Method != http.MethodPost {
				t.Errorf("filemoreajax 应该是 POST，实际 %s", r.Method)
			}
			pg := r.FormValue("pg")
			if pg == "1" {
				fmt.Fprint(w, `{"zt":1,"info":"sucess","text":[
					{"t":0,"id":"i51Y14iqki0h","name_all":"01_球球大作战_19.7.5.apk","size":"167.8 M"},
					{"t":1,"id":"https://ad.example/x","name_all":"推广","size":"1 M"}]}`)
			} else {
				fmt.Fprint(w, `{"zt":1,"info":"sucess","text":[]}`)
			}
		case r.URL.Path == "/i51Y14iqki0h":
			fmt.Fprint(w, `<script>const link = document.getElementById('ddown');
				link.href = '/tp/i51Y14iqki0h?webtp=abc';</script>`)
		case r.URL.Path == "/tp/i51Y14iqki0h":
			fmt.Fprintf(w, `<script>
				var vkjxld = 'https://dead-node.invalid/file/';
				if (typeof(killdns2)=='undefined'){ var vkjxld = '%s/file/'; }
				var hyggid = '?AmRTbQ4/BjdR'; </script>`, srv.URL)
		case r.URL.Path == "/file/":
			fmt.Fprint(w, `<script>$.ajax({ url : 'ajax.php',
				data : { 'file':'Bm4CIQEo','el':el,'sign':'BDVQMFw4' }});</script>`)
		case r.URL.Path == "/file/ajax.php":
			if r.FormValue("sign") != "BDVQMFw4" || r.FormValue("el") != "2" {
				t.Errorf("换链参数不对: %v", r.Form)
			}
			fmt.Fprint(w, `{"zt":1,"dom":null,"url":"https://h1066.lanosso.com/x.apk?fn=a.apk"}`)
		default:
			http.NotFound(w, r)
		}
	}))
	defer srv.Close()

	c := &Client{Share: srv.URL + "/b00oeee4pc", HTTP: srv.Client()}

	files, err := c.List()
	if err != nil {
		t.Fatalf("List: %v", err)
	}
	if len(files) != 1 {
		t.Fatalf("列表应该只剩 1 个（推广位被跳过），实际 %d: %+v", len(files), files)
	}
	if files[0].Key != "i51Y14iqki0h" || files[0].Size != 175951052 {
		t.Fatalf("文件解析不对: %+v", files[0])
	}

	link, err := c.Direct("i51Y14iqki0h")
	if err != nil {
		t.Fatalf("Direct: %v", err)
	}
	if !strings.HasPrefix(link, "https://h1066.lanosso.com/") {
		t.Fatalf("直链不对: %s", link)
	}
}

// 节点页已经直接给直链（本机被放行）时，不该再去 POST 验证。
func TestDirectWhenNodeGivesLink(t *testing.T) {
	var srv *httptest.Server
	srv = httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch r.URL.Path {
		case "/b00oeee4pc", "/iKEY":
			fmt.Fprint(w, `<script>link.href = '/tp/iKEY?webtp=1';</script>`)
		case "/tp/iKEY":
			fmt.Fprintf(w, `<script>var vkjxld = '%s/node/'; var hyggid = '?AmRT';</script>`, srv.URL)
		case "/node/":
			fmt.Fprint(w, `<div id="fix"><a href="https://h9.example/x.apk" id="ding">立即下载</a></div>
				<script>setTimeout('window.location.href="https://h9.example/x.apk";',1000);</script>`)
		default:
			t.Errorf("不该请求 %s", r.URL.Path)
			http.NotFound(w, r)
		}
	}))
	defer srv.Close()

	c := &Client{Share: srv.URL + "/b00oeee4pc", HTTP: srv.Client()}
	link, err := c.Direct("iKEY")
	if err != nil {
		t.Fatalf("Direct: %v", err)
	}
	if link != "https://h9.example/x.apk" {
		t.Fatalf("直链不对: %s", link)
	}
}

// 分享失效/页面变了要给明确错误，不能 panic。
func TestListBadShare(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		fmt.Fprint(w, "<html>请输入密码</html>")
	}))
	defer srv.Close()

	c := &Client{Share: srv.URL + "/b00oeee4pc", HTTP: srv.Client()}
	if _, err := c.List(); err == nil || !strings.Contains(err.Error(), "分享页解析失败") {
		t.Fatalf("期望分享页解析失败，实际 %v", err)
	}
	if _, err := c.Direct(""); err == nil {
		t.Fatal("空 key 应该报错")
	}
}
