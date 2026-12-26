plugins { kotlin("jvm") }
kotlin { jvmToolchain(17) }
val studioTest by tasks.registering(JavaExec::class) {
    dependsOn(tasks.testClasses)
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("air.podium.studio.StudioTestKt")
}
tasks.check { dependsOn(studioTest) }
