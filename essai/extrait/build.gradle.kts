plugins { kotlin("jvm") version "2.4.21"; application }
kotlin { jvmToolchain(21); sourceSets { main { kotlin.setSrcDirs(listOf("src")) } } }
dependencies { implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.2"); implementation("com.squareup.okhttp3:okhttp:4.12.0"); implementation("com.github.TeamNewPipe:nanojson:e9d656ddb49a412a5a0a5d5ef20ca7ef09549996") }
application { mainClass.set("ExtraitKt") }
