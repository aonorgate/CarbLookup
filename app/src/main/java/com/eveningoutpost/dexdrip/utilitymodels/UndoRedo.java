package com.eveningoutpost.dexdrip.utilitymodels;

import com.eveningoutpost.dexdrip.carblookup.UndoLogged;
import com.eveningoutpost.dexdrip.models.Calibration;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.models.UserError;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Created by jamorham on 16/06/2016.
 */
public class UndoRedo {

    private static int EXPIRY_TIME = (1000 * 60 * 30);
    private static String TAG = "UndoRedo";

    private static final List<Undo_item> undo_queue = new ArrayList<>();
    private static final List<Undo_item> redo_queue = new ArrayList<>();
    private static final Object queue_lock = new Object();

    public static boolean undoListHasItems()
    {
        synchronized (queue_lock) {
            return (undo_queue.size() > 0);
        }
    }
    public static boolean redoListHasItems()
    {
        synchronized (queue_lock) {
            return (redo_queue.size() > 0);
        }
    }

    public static void addUndoTreatment(String treatment_uuid)
    {
        if (treatment_uuid == null) return;
        synchronized (queue_lock) {
            undo_queue.add(new Undo_item(treatment_uuid,null));
            redo_queue.clear();
        }
    }

    /** For a treatment that a corrected one has replaced. */
    public static void forgetTreatment(final String uuid) {
        synchronized (queue_lock) {
            undo_queue.removeIf(item -> uuid.equals(item.Treatment_uuid));
        }
    }

    public static void addUndoCalibration(String calibration_uuid)
    {
        if (calibration_uuid == null) return;
        synchronized (queue_lock) {
            undo_queue.add(new Undo_item(null,calibration_uuid));
            redo_queue.clear();
        }
    }

    public static void purgeQueues() {
        final double now = JoH.ts();
        boolean queueChanged = false;
        synchronized (queue_lock) {
            for (Undo_item item : undo_queue) {
                if (item.expires < now) {
                    undo_queue.remove(item);
                    queueChanged = true;
                    break;
                }
            }
            for (Undo_item item : redo_queue) {
                if (item.expires < now) {
                    redo_queue.remove(item);
                    queueChanged = true;
                    break;
                }
            }
        }
        if (queueChanged) purgeQueues();
    }

    /** Treatments logged together, such as a meal and its dose, are undone and redone together. */
    public static void groupTreatments(final String... uuids) {
        final String group = UUID.randomUUID().toString();
        synchronized (queue_lock) {
            for (final String uuid : uuids) {
                final Undo_item item = find(undo_queue, uuid);
                if (item != null) item.group = group;
            }
        }
    }

    /** Undoes this treatment, and any logged together with it, however long ago. False if it has gone. */
    public static boolean undoTreatment(final String uuid) {
        synchronized (queue_lock) {
            final Undo_item item = find(undo_queue, uuid);
            if (item != null) return undoGroup(item);
        }
        if (Treatments.byuuid(uuid) == null) return false;
        Treatments.delete_by_uuid(uuid, true);
        UndoLogged.treatmentUndone(uuid);
        return true;
    }

    private static Undo_item find(final List<Undo_item> queue, final String uuid) {
        for (final Undo_item item : queue) {
            if (uuid.equals(item.Treatment_uuid)) return item;
        }
        return null;
    }

    private static List<Undo_item> loggedWith(final List<Undo_item> queue, final Undo_item item) {
        final List<Undo_item> items = new ArrayList<>();
        for (final Undo_item other : queue) {
            if (other == item || (item.group != null && item.group.equals(other.group))) items.add(other);
        }
        return items;
    }

    private static boolean undoGroup(final Undo_item first) {
        boolean undone = false;
        for (final Undo_item item : loggedWith(undo_queue, first)) {
            undo_queue.remove(item);
            final Treatments treatment = Treatments.byuuid(item.Treatment_uuid);
            if (treatment == null) {
                UserError.Log.e(TAG, "Nothing to undo: the treatment has already been deleted");
                continue;
            }
            item.saved_data = treatment.toJSON();
            item.expires = JoH.ts() + EXPIRY_TIME;
            redo_queue.add(item);
            Treatments.delete_by_uuid(item.Treatment_uuid, true);
            UndoLogged.treatmentUndone(item.Treatment_uuid);
            undone = true;
        }
        return undone;
    }

    public static boolean undoNextItem() {
        if (undoListHasItems()) {
            synchronized (queue_lock) {
                final int location = undo_queue.size() - 1;
                Undo_item item = undo_queue.get(location);
                if (item.Treatment_uuid != null) {
                    undoGroup(item);
                    return true;
                } else if (item.Calibration_uuid != null) {
                    // TODO try catch
                    Calibration calibration = Calibration.byuuid(item.Calibration_uuid);
                    if(calibration != null) {
                        item.saved_data = calibration.toS();
                        item.expires = JoH.ts() + EXPIRY_TIME;
                        redo_queue.add(item);
                        undo_queue.remove(location);
                        Calibration.clear_byuuid(item.Calibration_uuid, true); // from interactive
                        return true;
                    }
                }

            }
            return false;
        } else {
            return false;
        }

    }

    public static boolean redoNextItem()
    {
        if (redoListHasItems())
        {
            synchronized (queue_lock) {
                final int location = redo_queue.size() - 1;
                Undo_item item = redo_queue.get(location);
                // check saved data innit

                if (item.Treatment_uuid !=null)
                {
                    for (final Undo_item together : loggedWith(redo_queue, item)) {
                        redo_queue.remove(together);
                        // not as if it had arrived from elsewhere, or a dose a second after its
                        // meal would be merged into it
                        if (Treatments.restore(together.saved_data)) {
                            together.expires = JoH.ts() + EXPIRY_TIME;
                            undo_queue.add(together);
                            UndoLogged.treatmentRedone(together.Treatment_uuid);
                        }
                    }
                    return true;
                }

                // TODO do same for calibrations - not complete yet
                if (item.Calibration_uuid != null) {
                    JoH.static_toast_short("Cannot Redo calibrations yet :(");
                    //undo_queue.add(item);
                    redo_queue.remove(location);
                    return true;
                }


            }
            return false;
        }  else { return false; }

    }

    private static class Undo_item {
        public double expires;
        public String Treatment_uuid;
        public String Calibration_uuid;
        public String saved_data;
        public String group;


        public Undo_item(String treatment_uuid, String calibration_uuid) {
            expires = JoH.ts()+EXPIRY_TIME;
            Calibration_uuid = calibration_uuid;
            Treatment_uuid = treatment_uuid;
        }
    }

}