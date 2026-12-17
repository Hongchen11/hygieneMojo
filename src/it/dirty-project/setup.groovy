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

return true
