// Il motore dei percorsi, copiato senza modifiche: vedi LEGGIMI.md.
plugins {
    `java-library`
}

tasks.withType<JavaCompile>().configureEach {
    // La stessa versione di Java usata da BRouter.
    options.release.set(11)
}
