# Le code natif FreeRDP appelle ces méthodes par leur nom (JNI) : il ne faut ni les renommer ni les supprimer.
-keep class com.freerdp.freerdpcore.services.LibFreeRDP { *; }
-keep interface com.freerdp.freerdpcore.services.LibFreeRDP$* { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
