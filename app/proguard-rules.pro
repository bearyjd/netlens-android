# kotlinx-serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.ventouxlabs.netlens.**$$serializer { *; }
-keepclasseswithmembers class com.ventouxlabs.netlens.** { kotlinx.serialization.KSerializer serializer(...); }

# Ktor CIO engine
-keep class io.ktor.client.engine.cio.** { *; }
-keep class io.ktor.serialization.** { *; }
-dontwarn io.ktor.**

# dnsjava
-keep class org.xbill.DNS.** { *; }
-dontwarn org.xbill.DNS.**
# dnsjava ships JDK SPI service descriptors for InetAddressResolverProvider
# (JDK 18+) and the legacy Sun NameServiceDescriptor. Neither interface exists
# on Android, so R8 emits "missing service class" warnings; silence them here.
# Packaging excludes strip the files from the final APK; this silences R8.
-dontwarn java.net.spi.InetAddressResolverProvider
-dontwarn sun.net.spi.nameservice.NameServiceDescriptor

# Google Play Billing
-keep class com.android.billingclient.** { *; }
-keep class com.ventouxlabs.netlens.billing.** { *; }

# Tink (transitive of androidx.security:security-crypto). These annotations are
# referenced by Tink's bytecode but not on the runtime classpath; safe to ignore.
-dontwarn com.google.errorprone.annotations.**
-dontwarn com.google.j2objc.annotations.**
-dontwarn javax.annotation.**

# Kwik (DNS over QUIC). Its hostname check falls back to these for a certificate that has no
# alternative names, which Android lacks. Kwik then fails that handshake, as it should.
-dontwarn javax.naming.InvalidNameException
-dontwarn javax.naming.ldap.LdapName
-dontwarn javax.naming.ldap.Rdn
# Found by name, through ServiceLoader.
-keep class * implements tech.kwik.agent15.engine.KeyExchangeFactory { <init>(); }
