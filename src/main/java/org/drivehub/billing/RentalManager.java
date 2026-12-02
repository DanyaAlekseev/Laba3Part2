package org.drivehub.billing;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.drivehub.exception.DuplicateRentalException;
import org.drivehub.exception.InsufficientFundsException;
import org.drivehub.exception.InvalidEmailException;
import org.drivehub.exception.RentalNotFoundException;
import org.drivehub.model.Car;
import org.drivehub.service.NotificationService;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@RequiredArgsConstructor
public class RentalManager {
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    private final NotificationService notificationService;

    /** "База данных": email клиента -> арендованная машина. */
    @Getter
    private final Map<String, Car> database = new HashMap<>();

    // Статистика реально проведённых платежей (раньше была static, теперь у каждого менеджера своя)
    @Getter
    private int paidOrdersCount;
    @Getter
    private double paidRevenue;

    public void registerRental(String email, Car car) throws DuplicateRentalException {
        if (email == null || !EMAIL_PATTERN.matcher(email).matches()) {
            throw new InvalidEmailException("Некорректный Email: " + email);
        }
        if (car == null) {
            throw new IllegalArgumentException("Нельзя зарегистрировать аренду без машины (null)!");
        }
        if (database.containsKey(email)) {
            throw new DuplicateRentalException("Клиент с email " + email + " уже зарегистрирован!");
        }
        database.put(email, car);
    }

    public void processRentalByEmail(String email, int days) throws RentalNotFoundException, InsufficientFundsException {
        Car car = database.get(email);
        if (car == null) {
            throw new RentalNotFoundException("Клиент с email " + email + " не зарегистрирован в системе проката!");
        }

        double finalPrice = car.calculateBillingPrice(days);
        car.withdraw(finalPrice);

        paidRevenue += finalPrice;
        paidOrdersCount++;

        String insurances = car.getAppliedInsurances().stream()
                .map(i -> String.format(" Страховка: %s (%.2f руб. в день).", i.getName(), i.getPricePerDay()))
                .collect(Collectors.joining());
        String message = String.format(
                "Аренда оплачена. Клиент: %s. Машина: %s. Тариф: %s. Дней: %d. К оплате: %.2f руб.",
                car.getClientName(), car.getModel(), car.getTariff(), days, finalPrice) + insurances;
        notificationService.sendNotification(message, email);
    }

    public int getRentalCount() {
        return database.size();
    }

    // ===================== Аналитика (только Stream API, без for/while) =====================

    /** Все аренды дороже minAmount за указанное число дней (VIP-клиенты). */
    public List<Car> findVipClients(double minAmount, int days) {
        return database.values().stream()
                .filter(car -> car.calculateBillingPrice(days) > minAmount)
                .toList();
    }

    /** Ожидаемая выручка по всей базе за указанное число дней. */
    public double calculateTotalRevenue(int days) {
        double total = database.values().stream()
                .mapToDouble(car -> car.calculateBillingPrice(days))
                .sum();
        return Math.round(total * 100.0) / 100.0;
    }

    /** Количество аренд заданного тарифа (например, "PREMIER"). */
    public long countByTariff(String tariff) {
        return database.values().stream()
                .map(Car::getTariff)
                .filter(t -> t.equalsIgnoreCase(tariff))
                .count();
    }

    /** Группировка клиентов по тарифам: тариф -> список машин. */
    public Map<String, List<Car>> groupByTariff() {
        return database.values().stream()
                .collect(Collectors.groupingBy(Car::getTariff));
    }

    /** Статистика: тариф -> сколько аренд (отсортировано по названию тарифа). */
    public Map<String, Long> countsByTariff() {
        return database.values().stream()
                .collect(Collectors.groupingBy(Car::getTariff, TreeMap::new, Collectors.counting()));
    }
}
