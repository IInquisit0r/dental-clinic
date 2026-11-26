"""Модульные тесты процедурной реализации (unittest).

Запуск: python3 -m unittest -v test_clinic_scheduler
"""

import unittest
from datetime import date, time

import clinic_scheduler as cs

DAY = date(2026, 12, 7)


class FreeSlotsTests(unittest.TestCase):
    def setUp(self):
        self.c = cs.build_demo_clinic(DAY)

    def test_empty_day_returns_full_grid(self):
        # смена 09:00-15:00, визит 60 мин -> последнее начало 14:00
        slots = cs.find_free_slots(self.c, 1, DAY, 60)
        self.assertEqual(slots[0], time(9, 0))
        self.assertEqual(slots[-1], time(14, 0))
        self.assertEqual(len(slots), 21)

    def test_busy_interval_is_skipped(self):
        cs.book_appointment(self.c, 1, 1, DAY, time(10, 0), ["A16.07.002"])
        slots = cs.find_free_slots(self.c, 1, DAY, 60)
        self.assertIn(time(9, 0), slots)
        self.assertNotIn(time(9, 15), slots)
        self.assertNotIn(time(10, 30), slots)
        self.assertIn(time(11, 0), slots)

    def test_no_schedule_no_slots(self):
        self.assertEqual(cs.find_free_slots(self.c, 1, date(2026, 12, 8), 15), [])

    def test_duration_longer_than_shift(self):
        self.assertEqual(cs.find_free_slots(self.c, 3, DAY, 6 * 60), [])


class BookingTests(unittest.TestCase):
    def setUp(self):
        self.c = cs.build_demo_clinic(DAY)

    def test_successful_booking(self):
        app_id = cs.book_appointment(self.c, 1, 1, DAY, time(9, 0), ["A16.07.002"])
        app = self.c["appointments"][app_id]
        self.assertEqual(app["end"], time(10, 0))
        self.assertEqual(app["cabinet"], "101")
        self.assertEqual(app["status"], cs.STATUS_SCHEDULED)

    def test_doctor_conflict(self):
        cs.book_appointment(self.c, 1, 1, DAY, time(9, 0), ["A16.07.002"])
        with self.assertRaisesRegex(cs.BookingError, "Врач занят"):
            cs.book_appointment(self.c, 2, 1, DAY, time(9, 30), ["A16.07.002"])

    def test_adjacent_appointments_allowed(self):
        cs.book_appointment(self.c, 1, 1, DAY, time(9, 0), ["A16.07.002"])
        cs.book_appointment(self.c, 2, 1, DAY, time(10, 0), ["A16.07.002"])
        self.assertEqual(len(self.c["by_doctor_day"][(1, DAY)]), 2)

    def test_patient_conflict_with_other_doctor(self):
        cs.book_appointment(self.c, 1, 1, DAY, time(12, 0), ["A16.07.002"])
        with self.assertRaisesRegex(cs.BookingError, "Пациент уже записан"):
            cs.book_appointment(self.c, 1, 2, DAY, time(12, 30), ["A16.07.002"])

    def test_cabinet_conflict(self):
        # смены терапевта (до 15:00) и гигиениста (с 15:00) в кабинете 101 не пересекаются,
        # по графику, поэтому искусственно добавим смену гигиенисту в 101 утром
        cs.add_work_interval(self.c, 4, DAY, time(9, 0), time(11, 0), "101")
        cs.book_appointment(self.c, 1, 1, DAY, time(9, 0), ["A16.07.002"])
        with self.assertRaisesRegex(cs.BookingError, "Кабинет занят"):
            cs.book_appointment(self.c, 2, 4, DAY, time(9, 0), ["A16.07.051"])

    def test_outside_schedule(self):
        with self.assertRaisesRegex(cs.BookingError, "вне рабочего графика"):
            cs.book_appointment(self.c, 1, 1, DAY, time(14, 30), ["A16.07.002"])

    def test_wrong_specialty(self):
        with self.assertRaisesRegex(cs.BookingError, "не оказывается"):
            cs.book_appointment(self.c, 1, 3, DAY, time(9, 0), ["A16.07.002"])

    def test_off_grid_time(self):
        with self.assertRaisesRegex(cs.BookingError, "сеткой"):
            cs.book_appointment(self.c, 1, 1, DAY, time(9, 10), ["B01.065.001"])

    def test_unknown_patient_and_empty_services(self):
        with self.assertRaises(cs.BookingError):
            cs.book_appointment(self.c, 99, 1, DAY, time(9, 0), ["A16.07.002"])
        with self.assertRaises(cs.BookingError):
            cs.book_appointment(self.c, 1, 1, DAY, time(9, 0), [])

    def test_has_conflict_binary_search(self):
        busy = [(time(9, 0), time(10, 0), 1), (time(11, 0), time(12, 0), 2)]
        self.assertFalse(cs.has_conflict(busy, time(10, 0), time(11, 0)))
        self.assertTrue(cs.has_conflict(busy, time(9, 45), time(10, 15)))
        self.assertTrue(cs.has_conflict(busy, time(10, 30), time(11, 15)))
        self.assertTrue(cs.has_conflict(busy, time(8, 0), time(13, 0)))


class NearestSlotTests(unittest.TestCase):
    def test_picks_earliest_doctor(self):
        c = cs.build_demo_clinic(DAY)
        cs.book_appointment(c, 1, 1, DAY, time(9, 0), ["A16.07.030"])
        day, start, doctor = cs.find_nearest_slot(c, "терапевт", ["A16.07.030"], DAY)
        self.assertEqual((day, start, doctor), (DAY, time(10, 30), 1))

    def test_next_day_when_today_full(self):
        c = cs.build_demo_clinic(DAY)
        nxt = date(2026, 12, 8)
        cs.add_work_interval(c, 3, nxt, time(10, 0), time(12, 0), "103")
        cs.book_appointment(c, 1, 3, DAY, time(9, 0), ["A16.07.001"] * 6)
        self.assertEqual(cs.find_nearest_slot(c, "хирург", ["A16.07.001"], DAY)[0:2],
                         (nxt, time(10, 0)))

    def test_none_when_no_doctors(self):
        c = cs.build_demo_clinic(DAY)
        self.assertIsNone(cs.find_nearest_slot(c, "ортодонт", [], DAY, days=3))


class BillingTests(unittest.TestCase):
    def test_loyalty_levels(self):
        self.assertEqual(cs.loyalty_percent(0), 0)
        self.assertEqual(cs.loyalty_percent(29_999), 0)
        self.assertEqual(cs.loyalty_percent(30_000), 3)
        self.assertEqual(cs.loyalty_percent(100_000), 5)
        self.assertEqual(cs.loyalty_percent(1_000_000), 7)

    def test_invoice_and_completion(self):
        c = cs.build_demo_clinic(DAY)
        app = cs.book_appointment(c, 2, 1, DAY, time(9, 0),
                                  ["B01.065.001", "A16.07.002"])
        inv = cs.complete_appointment(c, app)
        self.assertEqual(inv["subtotal"], 7700)
        self.assertEqual(inv["percent"], 5)
        self.assertEqual(inv["total"], 7315.0)
        self.assertEqual(c["patients"][2]["paid_total"], 127_315.0)
        with self.assertRaises(cs.BookingError):
            cs.complete_appointment(c, app)


class CancelAndWaitlistTests(unittest.TestCase):
    def test_cancel_frees_slot_and_serves_waitlist(self):
        c = cs.build_demo_clinic(DAY)
        a1 = cs.book_appointment(c, 1, 1, DAY, time(9, 0), ["A16.07.002"])
        cs.add_to_waitlist(c, 2, "хирург", ["A16.07.001"], DAY)   # не подходит
        cs.add_to_waitlist(c, 3, "терапевт", ["A16.07.002"], DAY)
        new_id = cs.cancel_appointment(c, a1)
        self.assertIsNotNone(new_id)
        self.assertEqual(c["appointments"][new_id]["patient_id"], 3)
        self.assertEqual(c["appointments"][a1]["status"], cs.STATUS_CANCELLED)
        self.assertEqual(len(c["waitlist"]), 1)

    def test_no_show_does_not_rebook(self):
        c = cs.build_demo_clinic(DAY)
        a1 = cs.book_appointment(c, 1, 1, DAY, time(9, 0), ["A16.07.002"])
        cs.add_to_waitlist(c, 3, "терапевт", ["A16.07.002"], DAY)
        self.assertIsNone(cs.cancel_appointment(c, a1, no_show=True))
        self.assertEqual(c["appointments"][a1]["status"], cs.STATUS_NO_SHOW)
        self.assertIn(time(9, 0), cs.find_free_slots(c, 1, DAY, 60))

    def test_double_cancel_rejected(self):
        c = cs.build_demo_clinic(DAY)
        a1 = cs.book_appointment(c, 1, 1, DAY, time(9, 0), ["A16.07.002"])
        cs.cancel_appointment(c, a1)
        with self.assertRaises(cs.BookingError):
            cs.cancel_appointment(c, a1)


class ReportTests(unittest.TestCase):
    def test_load_sorted_desc(self):
        c = cs.build_demo_clinic(DAY)
        cs.book_appointment(c, 1, 3, DAY, time(9, 0), ["A16.07.001"] * 2)
        rows = cs.doctor_load_report(c, DAY)
        self.assertEqual(rows[0][0], "Ким А. С.")
        self.assertEqual(rows[0][3], 30.0)
        self.assertEqual([r[3] for r in rows], sorted([r[3] for r in rows], reverse=True))


class ValidationTests(unittest.TestCase):
    def test_service_validation(self):
        c = cs.create_clinic()
        with self.assertRaises(ValueError):
            cs.add_service(c, "X", "Bad", 20, 100, "терапевт")
        with self.assertRaises(ValueError):
            cs.add_service(c, "X", "Bad", 30, -1, "терапевт")

    def test_shift_validation(self):
        c = cs.create_clinic()
        with self.assertRaises(ValueError):
            cs.add_work_interval(c, 1, DAY, time(12, 0), time(9, 0), "101")


if __name__ == "__main__":
    unittest.main()
