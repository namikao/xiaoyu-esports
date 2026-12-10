// 敏感字符串解密的算法与密钥。密钥只存在 native，Kotlin/Java 里没有。
// 密文由同目录 gen.py 生成（两边密钥必须一致）。
// 不用 std::string / STL：那会把 libc++ 静态链进来，.so 从 15KB 涨到 320KB。
#pragma once

#include <cstddef>
#include <cstdint>

namespace xycrypt {

static const uint8_t kKey[] = {
    0x7d, 0x1c, 0x5a, 0xe3, 0x91, 0x2f, 0xb8, 0x64,
    0x0d, 0x77, 0xc2, 0x3e, 0x9a, 0x51, 0xe8, 0x16,
    0x4b, 0xaf, 0xd5, 0x38, 0x82, 0x6e, 0x07, 0xcb,
};
static const size_t kKeyLen = sizeof(kKey);

/** 明文上限：只解地址，几十字节就够 */
constexpr int kMaxPlain = 512;

inline int b64val(char c) {
    if (c >= 'A' && c <= 'Z') return c - 'A';
    if (c >= 'a' && c <= 'z') return c - 'a' + 26;
    if (c >= '0' && c <= '9') return c - '0' + 52;
    if (c == '+') return 62;
    if (c == '/') return 63;
    return -1;  // '=' 与空白直接跳过
}

/** base64(明文 XOR 密钥) -> out（NUL 结尾，返回长度；超 kMaxPlain 截断） */
inline int dec(const char* cipher, char* out) {
    int len = 0;
    int buf = 0;
    int bits = 0;
    for (const char* p = cipher; p != nullptr && *p != '\0'; ++p) {
        const int v = b64val(*p);
        if (v < 0) continue;
        buf = (buf << 6) | v;
        bits += 6;
        if (bits >= 8) {
            bits -= 8;
            if (len < kMaxPlain - 1) {
                const uint8_t raw = static_cast<uint8_t>((buf >> bits) & 0xff);
                out[len] = static_cast<char>(raw ^ kKey[len % kKeyLen]);
                ++len;
            }
            buf &= (1 << bits) - 1;
        }
    }
    out[len] = '\0';
    return len;
}

}  // namespace xycrypt
