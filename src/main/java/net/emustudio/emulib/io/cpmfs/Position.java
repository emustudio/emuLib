/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.cpmfs;

import javax.annotation.concurrent.NotThreadSafe;

/**
 * Mutable cursor to one CP/M record: a track and a logical sector.
 * <p>
 * A logical sector is the 0-based index of a 128-byte record within a track, as CP/M counts it before the BIOS
 * translates it with the skew table. CP/M allocates a block as consecutive logical sectors, so code that walks
 * through a block calls {@link #next(int)} instead of computing every position.
 * {@link CpmFormat#positionToOffset(Position)} translates a position to a byte offset in the disk image.
 * <p>
 * Positions are created by {@link CpmFormat#blockToPosition(int)}.
 */
@NotThreadSafe
public class Position {
    /**
     * Track number, starting at 0. Reserved (system) tracks are counted too.
     */
    public int track;

    /**
     * Logical sector within the track, starting at 0 and before skew translation.
     */
    public int sector;

    Position(int track, int sector) {
        this.track = track;
        this.sector = sector;
    }

    /**
     * Moves to the next logical sector. After the last sector of a track, moves to sector 0 of the next track.
     *
     * @param sectorsPerTrack logical sectors per track (SPT in the {@link DiskParameterBlock})
     */
    public void next(int sectorsPerTrack) {
        sector++;
        if (sector >= sectorsPerTrack) {
            track++;
            sector = 0;
        }
    }

    @Override
    public String toString() {
        return "T=" + track + " S=" + sector;
    }

    /**
     * Formats the position with the physical sector slot in the image instead of the logical sector.
     *
     * @param format CP/M format that translates the sector
     * @return track and physical sector
     */
    public String toString(CpmFormat format) {
        return "T=" + track + " S=" + format.physicalSector(this);
    }
}
