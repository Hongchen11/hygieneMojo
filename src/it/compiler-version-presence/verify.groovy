import groovy.json.JsonSlurper

def json = new JsonSlurper()
['target/hygiene-report.json', 'execution/target/hygiene-report.json'].each { path ->
    def report = json.parse(new File(basedir, path))
    assert report.findings.every { it.ruleId != 'HM-BLD-001' } : "unexpected Java version finding in ${path}: ${report.findings}"
}

return true
