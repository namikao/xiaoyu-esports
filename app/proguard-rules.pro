# Compose / Kotlin 元数据
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,MethodParameters

# hidden API bypass（反射调用）
-keep class org.lsposed.hiddenapibypass.** { *; }
-dontwarn org.lsposed.**

# 保留入口 Activity（manifest 引用，R8 会自动 keep，这里显式）
-keep class com.example.kernelsustyleuikit.app211.AppActivity { *; }

# JNI 按符号名查找：类名和 native 方法名都不能被混淆
-keepclasseswithmembernames class com.example.kernelsustyleuikit.app211.Crypt { native <methods>; }

# 不要打印混淆映射到产物
-printmapping mapping.txt
