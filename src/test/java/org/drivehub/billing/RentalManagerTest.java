package org.drivehub.billing;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.drivehub.exception.DuplicateRentalException;
import org.drivehub.exception.RentalNotFoundException;
import org.drivehub.model.Car;
import org.drivehub.model.CorporateCar;
import org.drivehub.model.Insurance;
import org.drivehub.model.PersonalCar;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RentalManagerTest {

    private final List<String> sentMessages = new ArrayList<>();
    private RentalManager manager;

    @BeforeEach
    void setUp() {
        // NotificationService - функциональный интерфейс, поэтому "заглушка" - это лямбда
        manager = new RentalManager((message, recipient) -> sentMessages.add(recipient + " | " + message));
    }

    @Test
    @DisplayName("6. Исключение: оплата по несуществующему Email")
    void shouldThrowWhenEmailNotFound() {
        // Arrange
        String unknownEmail = "ghost@mail.ru";

        // Act + Assert
        assertThrows(RentalNotFoundException.class, () -> manager.processRentalByEmail(unknownEmail, 3));
    }

    @Test
    @DisplayName("7. Stream API: findVipClients возвращает только аренды дороже порога")
    void shouldFindOnlyVipClientsAboveThreshold() throws DuplicateRentalException {
        // Arrange (аренда на 1 день, порог 2000 - строго "больше")
        Car regular = new PersonalCar("Lada Vesta", 1000, "ECONOMY", 100_000);     // 1000 - не VIP
        Car boundary = new PersonalCar("Kia Rio", 2000, "ECONOMY", 100_000);       // 2000 - равно порогу, не VIP
        Car comfort = new PersonalCar("Toyota Camry", 2000, "COMFORT", 100_000);   // 2800 - VIP
        Car corporate = new CorporateCar("Skoda Octavia", 1000, "ECONOMY", 3, 100_000); // 3000 - VIP
        manager.registerRental("regular@mail.ru", regular);
        manager.registerRental("boundary@mail.ru", boundary);
        manager.registerRental("comfort@mail.ru", comfort);
        manager.registerRental("corp@mail.ru", corporate);

        // Act
        List<Car> vip = manager.findVipClients(2000, 1);

        // Assert
        assertEquals(2, vip.size());
        assertTrue(vip.contains(comfort));
        assertTrue(vip.contains(corporate));
        assertFalse(vip.contains(regular));
        assertFalse(vip.contains(boundary));
    }

    @Test
    @DisplayName("8. Stream API: calculateTotalRevenue для известного набора аренд")
    void shouldCalculateTotalRevenue() throws DuplicateRentalException {
        // Arrange (2 дня)
        Car first = new PersonalCar("Lada Vesta", 1000, "ECONOMY", 100_000);       // 1000 * 2 = 2000
        Car second = new PersonalCar("Kia Rio", 500, "ECONOMY", 100_000);          // (500 + 100) * 2 = 1200
        second.addInsurance(new Insurance("КАСКО", 100));
        Car third = new CorporateCar("BMW 5", 1000, "BUSINESS", 2, 100_000);       // 1000 * 2.2 * 2 = 4400 * 2 = 8800
        manager.registerRental("a@mail.ru", first);
        manager.registerRental("b@mail.ru", second);
        manager.registerRental("c@mail.ru", third);

        // Act
        double total = manager.calculateTotalRevenue(2);

        // Assert: 2000 + 1200 + 8800
        assertEquals(12_000.0, total, 0.01);
    }

    @Test
    @DisplayName("9. Stream API: подсчет и группировка аренд по тарифам")
    void shouldCountAndGroupByTariff() throws DuplicateRentalException {
        // Arrange
        manager.registerRental("a@mail.ru", new PersonalCar("Lada Vesta", 1000, "ECONOMY", 1000));
        manager.registerRental("b@mail.ru", new PersonalCar("Kia Rio", 1000, "ECONOMY", 1000));
        manager.registerRental("c@mail.ru", new PersonalCar("Toyota Camry", 1000, "COMFORT", 1000));
        manager.registerRental("d@mail.ru", new CorporateCar("BMW 5", 1000, "PREMIER", 2, 1000));

        // Act
        long economyCount = manager.countByTariff("economy");
        Map<String, Long> counts = manager.countsByTariff();
        Map<String, List<Car>> groups = manager.groupByTariff();

        // Assert
        assertEquals(2, economyCount);
        assertEquals(2L, counts.get("ECONOMY"));
        assertEquals(1L, counts.get("COMFORT"));
        assertEquals(1L, counts.get("PREMIER"));
        assertEquals(3, groups.size());
        assertEquals(2, groups.get("ECONOMY").size());
    }

    @Test
    @DisplayName("10. Исключение: повторная регистрация того же Email")
    void shouldThrowWhenEmailAlreadyRegistered() throws DuplicateRentalException {
        // Arrange
        manager.registerRental("client@mail.ru", new PersonalCar("Lada Vesta", 1000, 1000));

        // Act + Assert
        assertThrows(DuplicateRentalException.class,
                () -> manager.registerRental("client@mail.ru", new PersonalCar("Kia Rio", 1000, 1000)));
    }

    @Test
    @DisplayName("11. Успешная оплата: списание денег, статистика и уведомление")
    void shouldWithdrawMoneyAndSendNotification() throws Exception {
        // Arrange: 1000 * 1.0 * 3 дня = 3000
        Car car = new PersonalCar("Lada Vesta", 1000, "ECONOMY", 10_000);
        manager.registerRental("client@mail.ru", car);

        // Act
        manager.processRentalByEmail("client@mail.ru", 3);

        // Assert
        assertEquals(7000.0, car.getClientBalance(), 0.01);
        assertEquals(1, manager.getPaidOrdersCount());
        assertEquals(3000.0, manager.getPaidRevenue(), 0.01);
        assertEquals(1, sentMessages.size());
        assertTrue(sentMessages.get(0).startsWith("client@mail.ru"));
        assertTrue(sentMessages.get(0).contains("Lada Vesta"));
    }
}
