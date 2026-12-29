// Keep these minimum versions until AGP resolves patched tooling on its own.
buildscript {
    dependencies {
        constraints {
            add("classpath", libs.tooling.bcprov)
            add("classpath", libs.tooling.bcpkix)
            add("classpath", libs.tooling.guava)
            add("classpath", libs.tooling.jdom)
            add("classpath", libs.tooling.jose4j)
            add("classpath", libs.tooling.lang)
        }
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.serialization) apply false
}