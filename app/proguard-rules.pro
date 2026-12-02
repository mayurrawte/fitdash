# The snapshot cache is Java-serialized; keep its class and field names so caches survive app updates.
-keep class app.fitdash.health.** { *; }
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}
