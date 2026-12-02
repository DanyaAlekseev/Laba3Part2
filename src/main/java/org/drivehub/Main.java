package org.drivehub;

import org.drivehub.billing.RentalManager;
import org.drivehub.exception.InsufficientFundsException;
import org.drivehub.exception.RentalNotFoundException;
import org.drivehub.model.Car;
import org.drivehub.model.CorporateCar;
import org.drivehub.model.Insurance;
import org.drivehub.model.PersonalCar;
import org.drivehub.model.PromoCode;
import org.drivehub.service.NotificationService;
import org.drivehub.service.impl.EmailNotification;
import org.drivehub.util.RentalDataGenerator;

import java.time.LocalDate;
import java.util.Comparator;

public class Main {
    private static final int USERS_COUNT = 50;
    private static final int RENTAL_DAYS = 7;
    private static final double VIP_THRESHOLD = 100_000;

    /** Действие, которое может выбросить исключение (нужно для демонстрации ошибок). */
    @FunctionalInterface
    private interface Action {
        void run() throws Exception;
    }

    public static void main(String[] args) {
        NotificationService emailService = new EmailNotification();
        RentalManager manager = new RentalManager(emailService);

        RentalDataGenerator.generate(manager, USERS_COUNT);
        System.out.println("Сгенерировано клиентов: " + manager.getRentalCount());

        printAnalytics(manager);
        demoPayments(manager);
        demoErrors(manager);
    }

    private static void printAnalytics(RentalManager manager) {
        System.out.println("\n=== АНАЛИТИКА STREAM API (аренда на " + RENTAL_DAYS + " дн.) ===");
        System.out.printf("Ожидаемая выручка по всей базе: %.2f руб.%n", manager.calculateTotalRevenue(RENTAL_DAYS));
        System.out.println("Аренд тарифа PREMIER: " + manager.countByTariff("PREMIER"));

        System.out.println("\nРаспределение по тарифам:");
        manager.countsByTariff()
                .forEach((tariff, count) -> System.out.printf("  - %-9s %d шт.%n", tariff, count));

        System.out.printf("%nVIP-клиенты (чек больше %.0f руб.): %d%n",
                VIP_THRESHOLD, manager.findVipClients(VIP_THRESHOLD, RENTAL_DAYS).size());
        System.out.println("Топ-5 самых дорогих аренд:");
        manager.getDatabase().values().stream()
                .sorted(Comparator.comparingDouble((Car car) -> car.calculateBillingPrice(RENTAL_DAYS)).reversed())
                .limit(5)
                .forEach(car -> System.out.printf("  * %s | %s | %s - %.2f руб.%n",
                        car.getClientName(), car.getModel(), car.getTariff(), car.calculateBillingPrice(RENTAL_DAYS)));
    }

    private static void demoPayments(RentalManager manager) {
        System.out.println("\n=== ОПЛАТА АРЕНДЫ (первые 3 клиента) ===");
        manager.getDatabase().keySet().stream()
                .limit(3)
                .forEach(email -> tryPay(manager, email, 3));
        System.out.printf("Оплачено аренд: %d, фактическая выручка: %.2f руб.%n",
                manager.getPaidOrdersCount(), manager.getPaidRevenue());
    }

    private static void tryPay(RentalManager manager, String email, int days) {
        try {
            manager.processRentalByEmail(email, days);
        } catch (RentalNotFoundException | InsufficientFundsException e) {
            System.out.println("[ОШИБКА ОПЛАТЫ]: " + e.getMessage());
        }
    }

    private static void demoErrors(RentalManager manager) {
        System.out.println("\n=== ПРОВЕРКА ОБРАБОТКИ ИСКЛЮЧЕНИЙ ===");
        String existingEmail = manager.getDatabase().keySet().iterator().next();
        Car existingCar = manager.getDatabase().get(existingEmail);
        LocalDate nextYear = LocalDate.now().plusYears(1);

        runDemo("Оплата для несуществующего Email",
                () -> manager.processRentalByEmail("fake@mail.com", 3));
        runDemo("Машина с отрицательной ценой",
                () -> new PersonalCar("test car", -500, 1000));
        runDemo("Машина с пустым названием",
                () -> new PersonalCar("   ", 1000, 1000));
        runDemo("Машина с неизвестным тарифом",
                () -> new PersonalCar("test car", 1000, "VIP", 1000));
        runDemo("Корпоративная машина с количеством 0",
                () -> new CorporateCar("test car", 1000, "ECONOMY", 0, 1000));
        runDemo("Страховка с отрицательной стоимостью",
                () -> new Insurance("Плохая страховка", -10));
        runDemo("Повторная регистрация того же Email",
                () -> manager.registerRental(existingEmail, existingCar));
        runDemo("Регистрация с некорректным Email",
                () -> manager.registerRental("wrong-email.ru", existingCar));
        runDemo("Просроченный промокод",
                () -> existingCar.addPromo(new PromoCode("OLD2020", 30, LocalDate.now().minusDays(1))));
        runDemo("Промокод с недопустимыми символами",
                () -> new PromoCode("BAD CODE", 10, nextYear));
        runDemo("Промокод со скидкой 150%",
                () -> new PromoCode("BIGSALE", 150, nextYear));
        runDemo("Оплата при нехватке средств (создан через Builder)", () -> {
            Car poorCar = PersonalCar.builder()
                    .model("Toyota mark II")
                    .baseDailyPrice(1500)
                    .tariff("ECONOMY")
                    .clientBalance(100)
                    .build();
            manager.registerRental("poor@mail.ru", poorCar);
            manager.processRentalByEmail("poor@mail.ru", 3);
        });
    }

    private static void runDemo(String title, Action action) {
        System.out.println("\n--- " + title + " ---");
        try {
            action.run();
            System.out.println("(исключения не было)");
        } catch (Exception e) {
            System.out.println("[ОШИБКА] " + e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }
}
