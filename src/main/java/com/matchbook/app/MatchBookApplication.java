package com.matchbook.app;

import com.matchbook.engine.MatchingEngine;
import com.matchbook.engine.naive.NaiveMatchingEngine;
import com.matchbook.engine.optimized.OptimizedMatchingEngine;
import com.matchbook.model.*;

import java.util.List;
import java.util.OptionalInt;
import java.util.Scanner;

public class MatchBookApplication {

    private static long timestamp = 1;

    public static void main(String[] args) {

        Scanner scanner = new Scanner(System.in);

        System.out.println("================================");
        System.out.println("       MATCHBOOK EXCHANGE");
        System.out.println("================================");
        System.out.println("Select matching engine:");
        System.out.println("1. Naive Engine");
        System.out.println("2. Optimized Engine");
        System.out.print("Choice: ");

        String choice = scanner.nextLine().trim();

        MatchingEngine engine;

        if (choice.equals("1")) {
            engine = new NaiveMatchingEngine();
            System.out.println("Naive engine selected.");
        } else if (choice.equals("2")) {
            engine = new OptimizedMatchingEngine();
            System.out.println("Optimized engine selected.");
        } else {
            System.out.println("Invalid choice. Exiting.");
            scanner.close();
            return;
        }

        printHelp();

        while (true) {

            System.out.print("\nMatchBook > ");
            String input = scanner.nextLine().trim();

            if (input.isEmpty()) {
                continue;
            }

            String[] parts = input.split("\\s+");
            String command = parts[0].toUpperCase();

            try {

                switch (command) {

                    case "BUY", "SELL" -> {

                        if (parts.length != 4) {
                            System.out.println("Usage: BUY/SELL <id> <price> <quantity>");
                            break;
                        }

                        long id = Long.parseLong(parts[1]);
                        int price = Integer.parseInt(parts[2]);
                        int quantity = Integer.parseInt(parts[3]);

                        OrderSide side = OrderSide.valueOf(command);

                        Order order = new Order(
                                id, side, price, quantity, timestamp
                        );

                        List<Trade> executedTrades = engine.submit(order);
                        timestamp++;

                        System.out.println("\nOrder accepted: " + order);

                        if (executedTrades.isEmpty()) {
                            System.out.println("No immediate match. Order added to book.");
                        } else {
                            System.out.println("\nTrades executed:");

                            for (Trade trade : executedTrades) {
                                System.out.println(
                                        "BUY ID: " + trade.buyOrderId()
                                        + " | SELL ID: " + trade.sellOrderId()
                                        + " | Price: " + trade.price()
                                        + " | Quantity: " + trade.quantity()
                                );
                            }
                        }

                        System.out.println(
                                "Remaining quantity: " + order.getRemainingQuantity()
                        );
                        System.out.println("Order status: " + order.getStatus());
                    }

                    case "CANCEL" -> {

                        if (parts.length != 2) {
                            System.out.println("Usage: CANCEL <id>");
                            break;
                        }

                        long id = Long.parseLong(parts[1]);

                        if (engine.cancel(id)) {
                            System.out.println("Order " + id + " cancelled.");
                        } else {
                            System.out.println("Order not found or cannot be cancelled.");
                        }
                    }

                    case "BOOK" -> displayBook(engine);

                    case "TRADES" -> displayTrades(engine);

                    case "HELP" -> printHelp();

                    case "EXIT" -> {
                        System.out.println("Exiting MatchBook.");
                        scanner.close();
                        return;
                    }

                    default -> System.out.println("Unknown command. Type HELP.");
                }

            } catch (Exception e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    private static void displayBook(MatchingEngine engine) {

        OrderBookSnapshot snapshot = engine.orderBook();

        System.out.println("\n========== ORDER BOOK ==========");

        System.out.println("\nBUY ORDERS (Highest price first)");

        if (snapshot.bids().isEmpty()) {
            System.out.println("No buy orders.");
        } else {
            for (RestingOrder order : snapshot.bids()) {
                System.out.println(
                        "ID: " + order.orderId()
                        + " | Price: " + order.price()
                        + " | Quantity: " + order.remainingQuantity()
                );
            }
        }

        System.out.println("\nSELL ORDERS (Lowest price first)");

        if (snapshot.asks().isEmpty()) {
            System.out.println("No sell orders.");
        } else {
            for (RestingOrder order : snapshot.asks()) {
                System.out.println(
                        "ID: " + order.orderId()
                        + " | Price: " + order.price()
                        + " | Quantity: " + order.remainingQuantity()
                );
            }
        }

        OptionalInt bestBid = engine.bestBid();
        OptionalInt bestAsk = engine.bestAsk();

        System.out.println("\nBest Bid: " +
                (bestBid.isPresent() ? bestBid.getAsInt() : "None"));

        System.out.println("Best Ask: " +
                (bestAsk.isPresent() ? bestAsk.getAsInt() : "None"));

        System.out.println("================================");
    }

    private static void displayTrades(MatchingEngine engine) {

        List<Trade> trades = engine.trades();

        System.out.println("\n========== TRADE HISTORY ==========");

        if (trades.isEmpty()) {
            System.out.println("No trades executed yet.");
            return;
        }

        for (Trade trade : trades) {
            System.out.println(
                    "BUY ID: " + trade.buyOrderId()
                    + " | SELL ID: " + trade.sellOrderId()
                    + " | Price: " + trade.price()
                    + " | Quantity: " + trade.quantity()
            );
        }

        System.out.println("Total trades: " + trades.size());
    }

    private static void printHelp() {

        System.out.println("\n========== COMMANDS ==========");
        System.out.println("BUY <id> <price> <quantity>");
        System.out.println("SELL <id> <price> <quantity>");
        System.out.println("CANCEL <id>");
        System.out.println("BOOK       - Display current order book");
        System.out.println("TRADES     - Display executed trades");
        System.out.println("HELP       - Display commands");
        System.out.println("EXIT       - Close application");
        System.out.println("==============================");
    }
}