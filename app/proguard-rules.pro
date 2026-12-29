# ---------------------------------------------------------------------------
# Gson 持久化模型（ProgressData 及嵌套类）——JSON 契约，禁止混淆
#
# 这里是 release 包「启动即崩」的根因所在，改动前务必读完：
#   1) 原规则包名写成了 com.kidsmat.app.data.model（该包不存在），
#      真实模型在 com.kidsmat.app.model，等于完全没有 keep；
#   2) 缺 -keepattributes Signature，R8 把字段泛型抹成 raw type，
#      Map<String, LevelState> 退化成 Map，Gson 只能产出 LinkedTreeMap，
#      后续任何 (LevelState) 强转都会 ClassCastException。
# 两者叠加的表现：混淆包写出的 JSON 用单字母 key（difficultyStates -> d），
# 再读回来时 key 匹配、泛型丢失，值变成 LinkedTreeMap，AppGraph#restoreDifficulty
# 一迭代就崩，Application 创建失败 → 应用无法启动。
#
# 结论：这个包下的类名、字段名、泛型签名三样都必须保留，缺一不可。
# ---------------------------------------------------------------------------
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod
-keep class com.kidsmat.app.model.** { *; }

# Gson 反射入口：TypeToken 的匿名子类必须在混淆后仍能被识别
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# ---------------------------------------------------------------------------
# Serializable：整轮题目与复盘记录通过 SavedStateHandle 落盘，
# 进程被回收后靠它原样还原（Question / AnswerSnapshot / PracticeRecord）
# ---------------------------------------------------------------------------
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    !static !transient <fields>;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}
