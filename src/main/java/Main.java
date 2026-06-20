import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class Main {
    static class Job {
        int number;
        Process process;
        List<String> command;

        Job(int number, Process process, List<String> command) {
            this.number = number;
            this.process = process;
            this.command = command;
        }
    }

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

    public static boolean isBuiltinCommand(String command) {
        return command.equals("exit")
                || command.equals("echo")
                || command.equals("pwd")
                || command.equals("cd")
                || command.equals("jobs")
                || command.equals("type");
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

    public static String formatCommand(List<String> tokens, boolean running) {
        String command = String.join(" ", tokens);
        return running ? command + " &" : command;
    }

    public static char markerForJob(int index, int jobCount) {
        if (index == jobCount - 1) {
            return '+';
        }
        if (index == jobCount - 2) {
            return '-';
        }
        return ' ';
    }

    public static void printJobLine(Job job, char marker, String status, PrintStream output) {
        boolean running = status.equals("Running");
        output.println("[" + job.number + "]" + marker + "  "
                + String.format("%-24s", status)
                + formatCommand(job.command, running));
    }

    public static void reapDoneJobs(List<Job> jobs, PrintStream output) {
        List<Job> doneJobs = new ArrayList<>();

        for (int i = 0; i < jobs.size(); i++) {
            Job job = jobs.get(i);

            if (!job.process.isAlive()) {
                job.process.exitValue();
                printJobLine(job, markerForJob(i, jobs.size()), "Done", output);
                doneJobs.add(job);
            }
        }

        jobs.removeAll(doneJobs);
    }

    public static int nextJobNumber(List<Job> jobs) {
        int highestJobNumber = 0;

        for (Job job : jobs) {
            if (job.number > highestJobNumber) {
                highestJobNumber = job.number;
            }
        }

        return highestJobNumber + 1;
    }

    public static int pipeIndex(List<String> tokens) {
        for (int i = 0; i < tokens.size(); i++) {
            if (tokens.get(i).equals("|")) {
                return i;
            }
        }

        return -1;
    }

    public static List<List<String>> splitPipelineCommands(List<String> tokens) {
        List<List<String>> commands = new ArrayList<>();
        List<String> currentCommand = new ArrayList<>();

        for (String token : tokens) {
            if (token.equals("|")) {
                if (!currentCommand.isEmpty()) {
                    commands.add(currentCommand);
                    currentCommand = new ArrayList<>();
                }
            } else {
                currentCommand.add(token);
            }
        }

        if (!currentCommand.isEmpty()) {
            commands.add(currentCommand);
        }

        return commands;
    }

    public static void applyOutputRedirect(ProcessBuilder pb, File stdoutFile, boolean appendStdout) {
        if (stdoutFile == null) {
            pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
        } else if (appendStdout) {
            pb.redirectOutput(ProcessBuilder.Redirect.appendTo(stdoutFile));
        } else {
            pb.redirectOutput(stdoutFile);
        }
    }

    public static void applyErrorRedirect(ProcessBuilder pb, File stderrFile, boolean appendStderr) {
        if (stderrFile == null) {
            pb.redirectError(ProcessBuilder.Redirect.INHERIT);
        } else if (appendStderr) {
            pb.redirectError(ProcessBuilder.Redirect.appendTo(stderrFile));
        } else {
            pb.redirectError(stderrFile);
        }
    }

    public static void runBuiltinCommand(
            List<String> tokens,
            File currentDirectory,
            List<Job> jobs,
            PrintStream output,
            PrintStream error) {

        String command = tokens.get(0);

        if (command.equals("echo")) {
            for (int i = 1; i < tokens.size(); i++) {
                if (i > 1) {
                    output.print(" ");
                }
                output.print(tokens.get(i));
            }
            output.println();
        } else if (command.equals("pwd")) {
            output.println(currentDirectory.getAbsolutePath());
        } else if (command.equals("jobs")) {
            printJobs(jobs, output);
        } else if (command.equals("type")) {
            if (tokens.size() > 1) {
                String target = tokens.get(1);

                if (isBuiltinCommand(target)) {
                    output.println(target + " is a shell builtin");
                } else {
                    String executablePath = findExecutable(target);

                    if (executablePath != null) {
                        output.println(target + " is " + executablePath);
                    } else {
                        error.println(target + ": not found");
                    }
                }
            }
        }
    }

    public static byte[] runExternalCommand(
            List<String> command,
            byte[] input,
            File currentDirectory,
            File stderrFile,
            boolean appendStderr,
            PrintStream error) throws IOException {

        if (findExecutable(command.get(0)) == null) {
            error.println(command.get(0) + ": command not found");
            return new byte[0];
        }

        ProcessBuilder pb = new ProcessBuilder(command);
        pb.directory(currentDirectory);
        pb.redirectOutput(ProcessBuilder.Redirect.PIPE);
        applyErrorRedirect(pb, stderrFile, appendStderr);

        if (input == null) {
            pb.redirectInput(ProcessBuilder.Redirect.INHERIT);
        } else {
            pb.redirectInput(ProcessBuilder.Redirect.PIPE);
        }

        Process process = pb.start();

        if (input != null) {
            try (OutputStream stdin = process.getOutputStream()) {
                stdin.write(input);
            }
        }

        byte[] output = process.getInputStream().readAllBytes();

        try {
            process.waitFor();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        return output;
    }

    public static boolean hasBuiltin(List<String> tokens) {
        for (List<String> command : splitPipelineCommands(tokens)) {
            if (!command.isEmpty() && isBuiltinCommand(command.get(0))) {
                return true;
            }
        }

        return false;
    }

    public static void runPipeline(
            List<String> tokens,
            File currentDirectory,
            List<Job> jobs,
            File stdoutFile,
            boolean appendStdout,
            File stderrFile,
            boolean appendStderr,
            PrintStream error) throws IOException {

        List<List<String>> commands = splitPipelineCommands(tokens);

        if (commands.size() < 2) {
            return;
        }

        if (hasBuiltin(tokens)) {
            if (commands.size() > 2) {
                return;
            }

            List<String> leftCommand = commands.get(0);
            List<String> rightCommand = commands.get(1);
            byte[] leftOutput;

            if (isBuiltinCommand(leftCommand.get(0))) {
                ByteArrayOutputStream builtinOutput = new ByteArrayOutputStream();
                runBuiltinCommand(
                        leftCommand,
                        currentDirectory,
                        jobs,
                        new PrintStream(builtinOutput),
                        error);
                leftOutput = builtinOutput.toByteArray();
            } else {
                leftOutput = runExternalCommand(leftCommand, null, currentDirectory, stderrFile, appendStderr, error);
            }

            OutputStream finalOutput = stdoutFile == null
                    ? System.out
                    : new FileOutputStream(stdoutFile, appendStdout);

            try {
                if (isBuiltinCommand(rightCommand.get(0))) {
                    runBuiltinCommand(
                            rightCommand,
                            currentDirectory,
                            jobs,
                            new PrintStream(finalOutput),
                            error);
                } else {
                    byte[] rightOutput = runExternalCommand(
                            rightCommand,
                            leftOutput,
                            currentDirectory,
                            stderrFile,
                            appendStderr,
                            error);
                    finalOutput.write(rightOutput);
                }
            } finally {
                finalOutput.flush();
                if (finalOutput != System.out) {
                    finalOutput.close();
                }
            }

            return;
        }

        List<ProcessBuilder> builders = new ArrayList<>();

        for (List<String> command : commands) {
            if (findExecutable(command.get(0)) == null) {
                error.println(command.get(0) + ": command not found");
                return;
            }

            ProcessBuilder pb = new ProcessBuilder(command);
            pb.directory(currentDirectory);
            applyErrorRedirect(pb, stderrFile, appendStderr);
            builders.add(pb);
        }

        applyOutputRedirect(builders.get(builders.size() - 1), stdoutFile, appendStdout);

        List<Process> processes = ProcessBuilder.startPipeline(builders);
        Process lastProcess = processes.get(processes.size() - 1);

        try {
            lastProcess.waitFor();

            for (int i = 0; i < processes.size() - 1; i++) {
                Process process = processes.get(i);
                if (process.isAlive()) {
                    process.destroy();
                }
            }

            for (Process process : processes) {
                process.waitFor();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public static void printJobs(List<Job> jobs, PrintStream output) {
        List<Job> doneJobs = new ArrayList<>();

        for (int i = 0; i < jobs.size(); i++) {
            Job job = jobs.get(i);
            boolean running = job.process.isAlive();
            String status = running ? "Running" : "Done";
            printJobLine(job, markerForJob(i, jobs.size()), status, output);

            if (!running) {
                job.process.exitValue();
                doneJobs.add(job);
            }
        }

        jobs.removeAll(doneJobs);
    }

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);

        File currentDirectory = new File(System.getProperty("user.dir"));
        List<Job> jobs = new ArrayList<>();

        while (true) {
            reapDoneJobs(jobs, System.out);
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
            String stderrPath = null;
            boolean appendStdout = false;
            boolean appendStderr = false;
            List<String> commandTokens = new ArrayList<>();

            for (int i = 0; i < tokens.size(); i++) {
                String token = tokens.get(i);

                if ((token.equals(">") || token.equals("1>")) && i + 1 < tokens.size()) {
                    stdoutPath = tokens.get(i + 1);
                    appendStdout = false;
                    i++;
                } else if ((token.equals(">>") || token.equals("1>>")) && i + 1 < tokens.size()) {
                    stdoutPath = tokens.get(i + 1);
                    appendStdout = true;
                    i++;
                } else if (token.equals("2>") && i + 1 < tokens.size()) {
                    stderrPath = tokens.get(i + 1);
                    appendStderr = false;
                    i++;
                } else if (token.equals("2>>") && i + 1 < tokens.size()) {
                    stderrPath = tokens.get(i + 1);
                    appendStderr = true;
                    i++;
                } else {
                    commandTokens.add(token);
                }
            }

            if (commandTokens.isEmpty()) {
                continue;
            }

            tokens = commandTokens;
            boolean runInBackground = false;

            if (tokens.get(tokens.size() - 1).equals("&")) {
                runInBackground = true;
                tokens.remove(tokens.size() - 1);
            }

            if (tokens.isEmpty()) {
                continue;
            }

            String command = tokens.get(0);
            boolean isBuiltin = isBuiltinCommand(command);
            File stdoutFile = null;
            File stderrFile = null;
            PrintStream output = System.out;
            PrintStream error = System.err;

            try {
                if (stdoutPath != null) {
                    if (stdoutPath.startsWith("/")) {
                        stdoutFile = new File(stdoutPath);
                    } else {
                        stdoutFile = new File(currentDirectory, stdoutPath);
                    }
                }

                if (stderrPath != null) {
                    if (stderrPath.startsWith("/")) {
                        stderrFile = new File(stderrPath);
                    } else {
                        stderrFile = new File(currentDirectory, stderrPath);
                    }
                }

                if (stdoutFile != null && isBuiltin) {
                    output = new PrintStream(new FileOutputStream(stdoutFile, appendStdout));
                }

                if (stderrFile != null && isBuiltin) {
                    error = new PrintStream(new FileOutputStream(stderrFile, appendStderr));
                }

                if (pipeIndex(tokens) != -1) {
                    runPipeline(tokens, currentDirectory, jobs, stdoutFile, appendStdout, stderrFile, appendStderr, error);
                }

                else if (command.equals("exit")) {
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

                else if (command.equals("jobs")) {
                    printJobs(jobs, output);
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
                                error.println("cd: " + path + ": No such file or directory");
                            }
                        } else {
                            error.println("cd: " + path + ": No such file or directory");
                        }
                    }
                }

                else if (command.equals("type")) {
                    if (tokens.size() > 1) {
                        String target = tokens.get(1);

                        if (isBuiltinCommand(target)) {

                            output.println(target + " is a shell builtin");
                        } else {
                            String executablePath = findExecutable(target);

                            if (executablePath != null) {
                                output.println(target + " is " + executablePath);
                            } else {
                                error.println(target + ": not found");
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
                                if (appendStdout) {
                                    pb.redirectOutput(ProcessBuilder.Redirect.appendTo(stdoutFile));
                                } else {
                                    pb.redirectOutput(stdoutFile);
                                }
                            } else {
                                pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                            }

                            if (stderrFile != null) {
                                if (appendStderr) {
                                    pb.redirectError(ProcessBuilder.Redirect.appendTo(stderrFile));
                                } else {
                                    pb.redirectError(stderrFile);
                                }
                            } else {
                                pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                            }

                            Process process = pb.start();

                            if (runInBackground) {
                                int jobNumber = nextJobNumber(jobs);
                                jobs.add(new Job(jobNumber, process, new ArrayList<>(tokens)));
                                output.println("[" + jobNumber + "] " + process.pid());
                            } else {
                                process.waitFor();
                            }

                        } catch (Exception e) {
                            e.printStackTrace();
                        }
                    } else {
                        error.println(command + ": command not found");
                    }
                }
            } catch (IOException e) {
                System.out.println(command + ": " + e.getMessage());
            } finally {
                if (output != System.out) {
                    output.close();
                }
                if (error != System.err) {
                    error.close();
                }
            }
        }

        scanner.close();
    }
}
