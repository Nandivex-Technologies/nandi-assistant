# R8 rules. ObjectBox, Hilt and Firebase ship their own consumer rules.

# ObjectBox's native vector search builds ObjectWithScore and IdWithScore by name from JNI. Nothing in Java calls them,
# so R8 removed them and every document search failed with ClassNotFoundException in a release build.
-keep class io.objectbox.query.** { *; }
