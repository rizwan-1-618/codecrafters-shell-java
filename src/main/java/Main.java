import java.io.File;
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

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);

        while (true) {
            System.out.print("$ ");

            String input = scanner.nextLine();

            if (input.isEmpty()) {
                continue;
            }

            String[] parts = input.split(" ", 2);
            String command = parts[0];

            if (command.equals("exit")) {
                break;
            }

            else if (command.equals("echo")) {
                System.out.println(parts.length > 1 ? parts[1] : "");
            }

            else if (command.equals("pwd")) {
                System.out.println(System.getProperty("user.dir"));
            }

            else if (command.equals("type")) {
                if (parts.length > 1) {
                    String target = parts[1].trim();

                    if (target.equals("echo")
                            || target.equals("exit")
                            || target.equals("type")
                            || target.equals("pwd")) {

                        System.out.println(target + " is a shell builtin");
                    } else {
                        String executablePath = findExecutable(target);

                        if (executablePath != null) {
                            System.out.println(target + " is " + executablePath);
                        } else {
                            System.out.println(target + ": not found");
                        }
                    }
                }
            }

            else {
                String executablePath = findExecutable(command);

                if (executablePath != null) {
                    try {
                        String[] commandParts = input.trim().split("\\s+");

                        ProcessBuilder pb = new ProcessBuilder(commandParts);
                        pb.environment().put("PATH", System.getenv("PATH"));
                        pb.inheritIO();

                        Process process = pb.start();
                        process.waitFor();

                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                } else {
                    System.out.println(command + ": command not found");
                }
            }
        }

        scanner.close();
    }
}