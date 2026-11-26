package ru.mirea.dentalclinic;

import ru.mirea.dentalclinic.model.Appointment;
import ru.mirea.dentalclinic.model.LoadReportRow;
import ru.mirea.dentalclinic.model.Specialty;
import ru.mirea.dentalclinic.model.WaitRequest;
import ru.mirea.dentalclinic.service.BillingService;
import ru.mirea.dentalclinic.service.ConsoleNotifier;
import ru.mirea.dentalclinic.service.LoyaltyDiscountPolicy;
import ru.mirea.dentalclinic.service.ScheduleService;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** Демонстрация объектно-ориентированной реализации. */
public class Main {
    public static void main(String[] args) {
        LocalDate day = LocalDate.of(2026, 12, 7);
        ClinicFactory c = new ClinicFactory(day, new ConsoleNotifier());
        ScheduleService svc = c.scheduleService;
        BillingService billing = new BillingService(new LoyaltyDiscountPolicy());

        Appointment a1 = svc.book(c.ivanov, c.orlova, day, LocalTime.of(9, 0), List.of(c.s("A16.07.002")), "phone");
        Appointment a2 = svc.book(c.petrova, c.orlova, day, LocalTime.of(10, 0), List.of(c.s("A16.07.030")), "site");
        System.out.println("Свободные окна " + c.orlova.getFullName() + " на 60 мин: "
                + svc.findFreeSlots(c.orlova, day, 60));
        svc.findNearest(Specialty.THERAPIST, List.of(c.s("A16.07.030")), day, 14)
                .ifPresent(o -> System.out.println("Ближайшее окно терапевта на 90 мин: "
                        + o.slot().start() + ", " + o.doctor().getFullName()));
        svc.addToWaitlist(new WaitRequest(c.sidorov, Specialty.THERAPIST, List.of(c.s("A16.07.002")), day));
        Appointment fromWaitlist = svc.cancel(a1).orElse(null);
        System.out.println("Отмена: " + a1 + " -> из листа ожидания: " + fromWaitlist);
        System.out.println("Счёт: " + billing.complete(a2));
        for (LoadReportRow r : svc.loadReport(day)) {
            System.out.println("Загрузка: " + r.doctor().getFullName() + " " + r.busyMin() + "/" + r.workMin()
                    + " мин = " + r.loadPercent() + "%");
        }
    }
}
