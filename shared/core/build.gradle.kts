plugins {
    id("flashdance.kmp-library")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(libs.datetime)
            implementation(libs.coroutines.core)
        }
        commonTest {
            // Fixtures that `shared/data`'s tests use too.
            kotlin.srcDir("src/testFixtures/kotlin")
            dependencies {
                implementation(libs.kotest.property)
                implementation(libs.coroutines.test)
            }
        }
    }
}
