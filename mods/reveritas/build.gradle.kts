import groovy.json.JsonSlurper

// -Pmod_version= names a test build
version = findProperty("mod_version") ?: (JsonSlurper().parse(file("manifest.json")) as Map<*, *>)["version"]!!
