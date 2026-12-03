# R8 rules for release builds.
#
# The app uses no reflection, serialization libraries or JNI, so the default
# rules from proguard-android-optimize.txt and the libraries' own consumer rules
# are enough. Add keep rules here if that changes.
