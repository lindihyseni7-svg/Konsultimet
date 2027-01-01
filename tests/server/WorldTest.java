package server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import common.Models.Slot;
import java.time.LocalDate;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import web.World;

class WorldTest {
    /** Një muaj kalon ditë pas dite: gjithmonë pesë ditë pune përpara, asgjë nga e kaluara, dhe asnjë termin i dyfishtë. */
    @Test
    void kalendariEcenVetBashkeMeDaten() throws Exception {
        World world = new World("prove1234567");
        try {
            for (int i = 0; i < 31; i++) {
                LocalDate today = LocalDate.now().plusDays(i);
                world.renew(today);
                List<Slot> slots = world.service.slots(null);
                TreeSet<LocalDate> ahead = new TreeSet<>();
                slots.forEach(slot -> {
                    assertFalse(slot.start().toLocalDate().isBefore(today));
                    if (slot.start().toLocalDate().isAfter(today)) {
                        ahead.add(slot.start().toLocalDate());
                    }
                });
                assertEquals(5, ahead.size(), "dita " + today);
                assertTrue(slots.stream().anyMatch(slot -> !slot.booked()));
                assertTrue(slots.stream().anyMatch(Slot::booked));
                assertEquals(slots.size(), slots.stream().map(slot -> slot.professorId() + " " + slot.start()).distinct().count());
            }
        } finally {
            world.close();
        }
    }

    @Test
    void terminiIFshireNukKthehet() throws Exception {
        World world = new World("prove1234567");
        try {
            Slot free = world.service.slots(null).stream().filter(slot -> !slot.booked()).findFirst().orElseThrow();
            world.service.deleteSlot(world.user(free.professorId()), free.id());
            int before = world.service.slots(null).size();
            world.renew(LocalDate.now());
            assertEquals(before, world.service.slots(null).size());
        } finally {
            world.close();
        }
    }
}
