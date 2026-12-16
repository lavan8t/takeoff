-repackageclasses ''
-allowaccessmodification

-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes SourceFile,LineNumberTable

-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
