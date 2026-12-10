#!/usr/bin/env python3
"""生成 Crypt.s() 用的密文：base64(明文 XOR 密钥)。

密钥同时写在 crypt_core.h 里（运行时解密用），改密钥要两边一起改。

  python3 gen.py enc "http://..."   明文 -> 密文
  python3 gen.py dec "<密文>"        密文 -> 明文
  python3 gen.py selftest           自检（含所有已入库的密文）
  python3 gen.py all                重新打印 App 里所有敏感地址的密文
"""
import base64
import sys

# 与 crypt_core.h 的 kKey 必须逐字节一致
KEY = bytes([
    0x7d, 0x1c, 0x5a, 0xe3, 0x91, 0x2f, 0xb8, 0x64,
    0x0d, 0x77, 0xc2, 0x3e, 0x9a, 0x51, 0xe8, 0x16,
    0x4b, 0xaf, 0xd5, 0x38, 0x82, 0x6e, 0x07, 0xcb,
])

PLAIN = [
    "http://189.105.81.196:8080",                                  # Api.BASE / BuildConfig.API_BASE
    "http://189.105.81.196:8081/api/v1/appearance?app_name=xiaoyu",  # RemoteAssets.API
    "http://189.105.81.196:8081/tutorial.html",                     # AppConfig.DEFAULT_TUTORIAL_MIRROR_URL
    "https://share.feijipan.com/s/gUy7qCeY",                        # AppConfig.DEFAULT_TUTORIAL_URL
    "https://11123.cn-nb2.rains3.com/xiaoyu/media/tutorial",         # TutorialData.CDN
    "https://xynb.club/",                                           # MainTabs.SHOP_URL
]


def xor(data: bytes) -> bytes:
    return bytes(b ^ KEY[i % len(KEY)] for i, b in enumerate(data))


def enc(plain: str) -> str:
    return base64.b64encode(xor(plain.encode("utf-8"))).decode("ascii")


def dec(cipher: str) -> str:
    return xor(base64.b64decode(cipher)).decode("utf-8")


def selftest() -> int:
    for p in PLAIN:
        assert dec(enc(p)) == p, p
    assert dec(enc("")) == ""
    print(f"selftest ok: {len(PLAIN)} 条往返一致")
    return 0


def main() -> int:
    cmd = sys.argv[1] if len(sys.argv) > 1 else "all"
    if cmd == "enc":
        print(enc(sys.argv[2]))
    elif cmd == "dec":
        print(dec(sys.argv[2]))
    elif cmd == "selftest":
        return selftest()
    elif cmd == "all":
        selftest()
        for p in PLAIN:
            print(f"{enc(p)}  <-  {p}")
    else:
        print(__doc__)
        return 2
    return 0


if __name__ == "__main__":
    sys.exit(main())
