package com.example.kernelsustyleuikit.app211

/**
 * 敏感字符串（服务器地址等）的运行时解密：base64(明文 XOR 密钥)，密钥在 libxycrypt.so 里。
 * 密文用 `python3 app/src/main/cpp/crypt/gen.py enc "<明文>"` 生成，明文只写注释。
 * 注意：字符串常量会被打进 dex 的字符串池，别把明文塞进常量。
 */
object Crypt {
    init {
        System.loadLibrary("xycrypt")
    }

    /** 密文 -> 明文；名字短是为了调用处不啰嗦。 */
    fun s(cipher: String): String = dec(cipher)

    private external fun dec(cipher: String): String
}
