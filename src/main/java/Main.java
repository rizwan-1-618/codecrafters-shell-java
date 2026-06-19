import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);

        while (true) {
            System.out.print("$ ");
            String input = scanner.nextLine();

            String[] parts = input.split(" ", 2);
            String command = parts[0];

            if (command.equals("exit")) {
                break;
            } 
            else if (command.equals("echo")) {
                System.out.println(parts.length > 1 ? parts[1] : "");
            } 
            else if (command.equals("type")) {
                if (parts.length > 1) {
                    String target = parts[1];

                    if (target.equals("echo") ||
                        target.equals("exit") ||
                        target.equals("type")) {

                        System.out.println(target + " is a shell builtin");
                    } else {
                        System.out.println(target + ": not found");
                    }
                }
            } 
            else {
                System.out.println(command + ": command not found");
            }
        }

        scanner.close();
    }
}