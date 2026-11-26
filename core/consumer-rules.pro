# Applied to apps that use the SDK, when they shrink their code with R8.
-keep class com.remaply.maps.RemaplyInitializer
# Ktor references optional JVM classes that Android does not have.
-dontwarn java.lang.management.**
-dontwarn org.slf4j.**
