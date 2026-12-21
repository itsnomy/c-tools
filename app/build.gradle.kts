plugins {
                id("com.android.application")
                id("org.jetbrains.kotlin.android")
            }

            android {
                namespace = "com.ctools.itsnomy"
                compileSdk = 36

                defaultConfig {
                    applicationId = "com.ctools.itsnomy"
                    minSdk = 28
                    targetSdk = 36
                    versionCode = 2
                    versionName = "1.2"
                }

                buildTypes {
                    debug {
                        isMinifyEnabled = true
                        isShrinkResources = true
                        isDebuggable = false
                        proguardFiles(
                            getDefaultProguardFile("proguard-android-optimize.txt"),
                            "proguard-rules.pro"
                        )
                    }
                }

                compileOptions {
                    sourceCompatibility = JavaVersion.VERSION_17
                    targetCompatibility = JavaVersion.VERSION_17
                }
                kotlinOptions { jvmTarget = "17" }
                buildFeatures { compose = true }
                composeOptions { kotlinCompilerExtensionVersion = "1.5.10" }
            }

            dependencies {
                testImplementation("junit:junit:4.13.2")
                implementation("androidx.core:core-ktx:1.8.0")
                implementation("androidx.activity:activity-compose:1.5.1")
implementation("androidx.compose.ui:ui:1.3.0")
implementation("androidx.compose.foundation:foundation:1.3.0")
implementation("androidx.compose.material3:material3:1.0.0")
            }
