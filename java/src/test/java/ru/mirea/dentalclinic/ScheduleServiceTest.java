package ru.mirea.dentalclinic;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.mirea.dentalclinic.exception.BookingException;
import ru.mirea.dentalclinic.exception.OutsideScheduleException;
import ru.mirea.dentalclinic.exception.SlotConflictException;
import ru.mirea.dentalclinic.model.Appointment;
import ru.mirea.dentalclinic.model.AppointmentStatus;
import ru.mirea.dentalclinic.model.LoadReportRow;
import ru.mirea.dentalclinic.model.Specialty;
import ru.mirea.dentalclinic.model.WaitRequest;
import ru.mirea.dentalclinic.service.ScheduleService;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ScheduleServiceTest {
    static final LocalDate DAY = LocalDate.of(2026, 12, 7);
    ClinicFactory c;
    ScheduleService svc;
    RecordingNotifier notifier;

    @BeforeEach
    void setUp() {
        notifier = new RecordingNotifier();
        c = new ClinicFactory(DAY, notifier);
        svc = c.scheduleService;
    }

    private Appointment book(int patient, ru.mirea.dentalclinic.model.Doctor d, int h, int m, String... codes) {
        var p = c.patients.findById(patient).orElseThrow();
        return svc.book(p, d, DAY, LocalTime.of(h, m), java.util.Arrays.stream(codes).map(c::s).toList(), "phone");
    }

    @Test
    void emptyDayGivesFullGrid() {
        List<LocalTime> slots = svc.findFreeSlots(c.orlova, DAY, 60);
        assertEquals(LocalTime.of(9, 0), slots.get(0));
        assertEquals(LocalTime.of(14, 0), slots.get(slots.size() - 1));
        assertEquals(21, slots.size());
    }

    @Test
    void busyIntervalIsSkipped() {
        book(1, c.orlova, 10, 0, "A16.07.002");
        List<LocalTime> slots = svc.findFreeSlots(c.orlova, DAY, 60);
        assertTrue(slots.contains(LocalTime.of(9, 0)));
        assertFalse(slots.contains(LocalTime.of(9, 15)));
        assertFalse(slots.contains(LocalTime.of(10, 30)));
        assertTrue(slots.contains(LocalTime.of(11, 0)));
    }

    @Test
    void noScheduleNoSlots() {
        assertTrue(svc.findFreeSlots(c.orlova, DAY.plusDays(1), 15).isEmpty());
    }

    @Test
    void successfulBookingSendsNotification() {
        Appointment a = book(1, c.orlova, 9, 0, "A16.07.002");
        assertEquals(LocalTime.of(10, 0), a.getSlot().end());
        assertEquals("101", a.getCabinet());
        assertEquals(AppointmentStatus.SCHEDULED, a.getStatus());
        assertEquals(1, notifier.messages.size());
    }

    @Test
    void doctorConflict() {
        book(1, c.orlova, 9, 0, "A16.07.002");
        assertThrows(SlotConflictException.class, () -> book(2, c.orlova, 9, 30, "A16.07.002"));
    }

    @Test
    void adjacentAppointmentsAllowed() {
        book(1, c.orlova, 9, 0, "A16.07.002");
        assertDoesNotThrow(() -> book(2, c.orlova, 10, 0, "A16.07.002"));
    }

    @Test
    void patientConflictWithOtherDoctor() {
        book(1, c.orlova, 12, 0, "A16.07.002");
        var ex = assertThrows(SlotConflictException.class, () -> book(1, c.safonov, 12, 30, "A16.07.002"));
        assertTrue(ex.getMessage().contains("Пациент"));
    }

    @Test
    void cabinetConflict() {
        c.shift(c.belova, DAY, 9, 11, "101");
        book(1, c.orlova, 9, 0, "A16.07.002");
        var ex = assertThrows(SlotConflictException.class, () -> book(2, c.belova, 9, 0, "A16.07.051"));
        assertTrue(ex.getMessage().contains("Кабинет"));
    }

    @Test
    void outsideScheduleAndOffGrid() {
        assertThrows(OutsideScheduleException.class, () -> book(1, c.orlova, 14, 30, "A16.07.002"));
        assertThrows(OutsideScheduleException.class, () -> book(1, c.orlova, 9, 10, "B01.065.001"));
    }

    @Test
    void wrongSpecialtyAndEmptyServices() {
        assertThrows(BookingException.class, () -> book(1, c.kim, 9, 0, "A16.07.002"));
        assertThrows(BookingException.class,
                () -> svc.book(c.ivanov, c.orlova, DAY, LocalTime.of(9, 0), List.of(), "phone"));
    }

    @Test
    void nearestPicksEarliestDoctor() {
        book(1, c.orlova, 9, 0, "A16.07.030");
        var offer = svc.findNearest(Specialty.THERAPIST, List.of(c.s("A16.07.030")), DAY, 14).orElseThrow();
        assertEquals(LocalTime.of(10, 30), offer.slot().start());
        assertEquals(c.orlova, offer.doctor());
    }

    @Test
    void nearestMovesToNextDay() {
        c.shift(c.kim, DAY.plusDays(1), 10, 12, "103");
        svc.book(c.ivanov, c.kim, DAY, LocalTime.of(9, 0), Collections.nCopies(6, c.s("A16.07.001")), "phone");
        var offer = svc.findNearest(Specialty.SURGEON, List.of(c.s("A16.07.001")), DAY, 14).orElseThrow();
        assertEquals(DAY.plusDays(1), offer.slot().date());
        assertEquals(LocalTime.of(10, 0), offer.slot().start());
    }

    @Test
    void nearestEmptyWhenNoDoctors() {
        assertTrue(svc.findNearest(Specialty.ORTHODONTIST, List.of(), DAY, 3).isEmpty());
    }

    @Test
    void cancelServesWaitlist() {
        Appointment a1 = book(1, c.orlova, 9, 0, "A16.07.002");
        svc.addToWaitlist(new WaitRequest(c.petrova, Specialty.SURGEON, List.of(c.s("A16.07.001")), DAY));
        svc.addToWaitlist(new WaitRequest(c.sidorov, Specialty.THERAPIST, List.of(c.s("A16.07.002")), DAY));
        Appointment created = svc.cancel(a1).orElseThrow();
        assertEquals(c.sidorov, created.getPatient());
        assertEquals(AppointmentStatus.CANCELLED, a1.getStatus());
        assertEquals(1, svc.waitlistSize());
    }

    @Test
    void noShowFreesSlotWithoutRebooking() {
        Appointment a1 = book(1, c.orlova, 9, 0, "A16.07.002");
        svc.markNoShow(a1);
        assertEquals(AppointmentStatus.NO_SHOW, a1.getStatus());
        assertTrue(svc.findFreeSlots(c.orlova, DAY, 60).contains(LocalTime.of(9, 0)));
    }

    @Test
    void doubleCancelRejected() {
        Appointment a1 = book(1, c.orlova, 9, 0, "A16.07.002");
        svc.cancel(a1);
        assertThrows(BookingException.class, () -> svc.cancel(a1));
    }

    @Test
    void loadReportSortedDesc() {
        svc.book(c.ivanov, c.kim, DAY, LocalTime.of(9, 0), Collections.nCopies(2, c.s("A16.07.001")), "phone");
        List<LoadReportRow> rows = svc.loadReport(DAY);
        assertEquals(c.kim, rows.get(0).doctor());
        assertEquals(30.0, rows.get(0).loadPercent());
    }
}
