import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class Main {

    public static String findExecutable(String command) {
        String pathEnv = System.getenv("PATH");

        if (pathEnv == null) {
            return null;
        }

        String[] directories = pathEnv.split(File.pathSeparator);

        for (String dir : directories) {
            File file = new File(dir, command);

            if (file.exists() && file.isFile() && file.canExecute()) {
                return file.getAbsolutePath();
            }
        }

        return null;
    }

    public static List<String> parseCommand(String input) {
        List<String> args = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;

        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);

            if (c == '\\' && inDoubleQuote) {
                if (i + 1 < input.length()) {
                    char next = input.charAt(i + 1);

                    if (next == '"' || next == '\\') {
                        current.append(next);
                        i++;
                    } else {
                        current.append(c);
                    }
                } else {
                    current.append(c);
                }
            }

            else if (c == '\\' && !inSingleQuote) {
                if (i + 1 < input.length()) {
                    current.append(input.charAt(i + 1));
                    i++;
                } else {
                    current.append(c);
                }
            }

            else if (c == '\'' && !inDoubleQuote) {
                inSingleQuote = !inSingleQuote;
            }

            else if (c == '"' && !inSingleQuote) {
                inDoubleQuote = !inDoubleQuote;
            }

            else if (Character.isWhitespace(c)
                    && !inSingleQuote
                    && !inDoubleQuote) {

                if (current.length() > 0) {
                    args.add(current.toString());
                    current.setLength(0);
                }
            }

            else {
                current.append(c);
            }
        }

        if (current.length() > 0) {
            args.add(current.toString());
        }

        return args;
    }

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);

        File currentDirectory = new File(System.getProperty("user.dir"));

        while (true) {
            System.out.print("$ ");

            String input = scanner.nextLine();

            if (input.isEmpty()) {
                continue;
            }

            List<String> tokens = parseCommand(input);

            if (tokens.isEmpty()) {
                continue;
            }

            String stdoutPath = null;
            List<String> commandTokens = new ArrayList<>();

            for (int i = 0; i < tokens.size(); i++) {
                String token = tokens.get(i);

                if ((token.equals(">") || token.equals("1>")) && i + 1 < tokens.size()) {
                    stdoutPath = tokens.get(i + 1);
                    i++;
                } else {
                    commandTokens.add(token);
                }
            }

            if (commandTokens.isEmpty()) {
                continue;
            }

            tokens = commandTokens;
            String command = tokens.get(0);
            boolean isBuiltin = command.equals("exit")
                    || command.equals("echo")
                    || command.equals("pwd")
                    || command.equals("cd")
                    || command.equals("type");
            File stdoutFile = null;
            PrintStream output = System.out;

            try {
                if (stdoutPath != null) {
                    if (stdoutPath.startsWith("/")) {
                        stdoutFile = new File(stdoutPath);
                    } else {
                        stdoutFile = new File(currentDirectory, stdoutPath);
                    }
                }

                if (stdoutFile != null && isBuiltin) {
                    output = new PrintStream(new FileOutputStream(stdoutFile));
                }

                if (command.equals("exit")) {
                    break;
                }

                else if (command.equals("echo")) {
                    for (int i = 1; i < tokens.size(); i++) {
                        if (i > 1) {
                            output.print(" ");
                        }
                        output.print(tokens.get(i));
                    }
                    output.println();
                }

                else if (command.equals("pwd")) {
                    output.println(currentDirectory.getAbsolutePath());
                }

                else if (command.equals("cd")) {
                    if (tokens.size() > 1) {
                        String path = tokens.get(1);

                        File newDir;

                        if (path.equals("~")) {
                            newDir = new File(System.getenv("HOME"));
                        } else if (path.startsWith("/")) {
                            newDir = new File(path);
                        } else {
                            newDir = new File(currentDirectory, path);
                        }

                        if (newDir.exists() && newDir.isDirectory()) {
                            try {
                                currentDirectory = newDir.getCanonicalFile();
                            } catch (IOException e) {
                                output.println("cd: " + path + ": No such file or directory");
                            }
                        } else {
                            output.println("cd: " + path + ": No such file or directory");
                        }
                    }
                }

                else if (command.equals("type")) {
                    if (tokens.size() > 1) {
                        String target = tokens.get(1);

                        if (target.equals("echo")
                                || target.equals("exit")
                                || target.equals("type")
                                || target.equals("pwd")
                                || target.equals("cd")) {

                            output.println(target + " is a shell builtin");
                        } else {
                            String executablePath = findExecutable(target);

                            if (executablePath != null) {
                                output.println(target + " is " + executablePath);
                            } else {
                                output.println(target + ": not found");
                            }
                        }
                    }
                }

                else {
                    String executablePath = findExecutable(command);

                    if (executablePath != null) {
                        try {
                            String[] commandParts = tokens.toArray(new String[0]);

                            ProcessBuilder pb = new ProcessBuilder(commandParts);
                            pb.directory(currentDirectory);

                            if (stdoutFile != null) {
                                pb.redirectOutput(stdoutFile);
                                pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                            } else {
                                pb.inheritIO();
                            }

                            Process process = pb.start();
                            process.waitFor();

                        } catch (Exception e) {
                            e.printStackTrace();
                        }
                    } else {
                        output.println(command + ": command not found");
                    }
                }
            } catch (IOException e) {
                System.out.println(command + ": " + e.getMessage());
            } finally {
                if (output != System.out) {
                    output.close();
                }
            }
        }

        scanner.close();
    }
}
