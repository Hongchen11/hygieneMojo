// the violations are generated here so the hygieneMojo repo itself never contains them

def write = { String path, String text ->
    def f = new File(basedir, path)
    f.parentFile.mkdirs()
    f.text = text
}

def ours = '<' * 7
def sep = '=' * 7
def theirs = '>' * 7

write('src/main/java/demo/App.java', """package demo;

public class App {
${ours} HEAD
    static final int VERSION = 1;
${sep}
    static final int VERSION = 2;
${theirs} feature
}
""")

write('src/main/resources/application.properties', 'server.port=8080\ndb.pass' + 'word=hunter2hunter2\n')
write('.env', 'API_TOKEN=abc\n')
write('src/main/java/demo/Hidden.java', 'package demo;\n// ' + (char) 0x202E + ' hidden\nclass Hidden {}\n')
write('.mcp.json', '{"mcpServers": {"demo": {"command": "npx", "args": ["-y", "demo-mcp"]}}}\n')
write('src/main/resources/db/migration/V1__a.sql', 'select 1;\n')
write('src/main/resources/db/migration/V1__b.sql', 'select 1;\n')

write('src/main/resources/demo.properties', 'db.pass' + 'word=hunter2hunter2\n')
write('hygiene-waivers.json', """{"waivers": [
  {"ruleId": "HM-SEC-001", "file": "src/main/resources/demo.properties", "reason": "demo data", "expires": "2999-12-31"},
  {"ruleId": "HM-GOV-002", "reason": "license is being discussed", "expires": "2020-01-31"}
]}
""")

return true
