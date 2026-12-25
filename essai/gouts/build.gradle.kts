plugins { kotlin("jvm") version "2.4.21"; application }
kotlin { jvmToolchain(21); sourceSets { main { kotlin.setSrcDirs(listOf("src")) } } }
dependencies { implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.2"); implementation("com.squareup.okhttp3:okhttp:4.12.0") }
application { mainClass.set("EssaiKt") }
