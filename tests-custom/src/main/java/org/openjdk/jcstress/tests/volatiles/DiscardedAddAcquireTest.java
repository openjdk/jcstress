/*
 * Copyright (c) 2026, Oracle and/or its affiliates. All rights reserved.
 * DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS FILE HEADER.
 *
 * This code is free software; you can redistribute it and/or modify it
 * under the terms of the GNU General Public License version 2 only, as
 * published by the Free Software Foundation.
 *
 * This code is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE.  See the GNU General Public License
 * version 2 for more details (a copy is included in the LICENSE file that
 * accompanied this code).
 *
 * You should have received a copy of the GNU General Public License version
 * 2 along with this work; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin St, Fifth Floor, Boston, MA 02110-1301 USA.
 *
 * Please contact Oracle, 500 Oracle Parkway, Redwood Shores, CA 94065 USA
 * or visit www.oracle.com if you need additional information or have any
 * questions.
 */

/*
 * JDK-8398834 - volatile getAndAdd with discarded return value must retain acquire.
 * On a build with a bug, C2 reduces it to staddal (without acquire), so 1,0 may be observed.
 * You must use volatile getAndAdd, not getAndAddAcquire:
 * The getAndAddAcquire method uses ldar+casl, and it doesn't go through the zr path at all, so this bug cannot be caught.
 */
package org.openjdk.jcstress.tests.volatiles;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;

import org.openjdk.jcstress.annotations.Actor;
import org.openjdk.jcstress.annotations.Expect;
import org.openjdk.jcstress.annotations.JCStressTest;
import org.openjdk.jcstress.annotations.Outcome;
import org.openjdk.jcstress.annotations.State;
import org.openjdk.jcstress.infra.results.II_Result;

@JCStressTest
@Outcome(id = "0, 0", expect = Expect.ACCEPTABLE,
         desc = "Reader did not observe the release yet; any data value is OK.")
@Outcome(id = "0, 1", expect = Expect.ACCEPTABLE,
         desc = "Reader did not observe the release in r1, but saw the new data.")
@Outcome(id = "1, 1", expect = Expect.ACCEPTABLE,
         desc = "Acquire observed the release; the earlier data write is visible.")
@Outcome(id = "1, 0", expect = Expect.FORBIDDEN,
         desc = "Acquire lost: getAndAdd() observed the release but the earlier data write is not visible.")
@State
public class DiscardedAddAcquireTest {

    int data;
    int flag;

    static final VarHandle DATA;
    static final VarHandle FLAG;

    static {
        try {
            MethodHandles.Lookup l = MethodHandles.lookup();
            DATA = l.findVarHandle(DiscardedAddAcquireTest.class, "data", int.class);
            FLAG = l.findVarHandle(DiscardedAddAcquireTest.class, "flag", int.class);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @Actor
    public void writer() {
        DATA.setOpaque(this, 1);   // plain-ish write, no release of its own
        FLAG.setRelease(this, 1);  // release publishes the data write
    }

    @Actor
    public void reader(II_Result r) {
        r.r1 = (int) FLAG.getOpaque(this); // did the release become visible?
        FLAG.getAndAdd(this, 0);           // result discarded: must still be an acquire
        r.r2 = (int) DATA.getOpaque(this); // must not be reordered before the acquire
    }
}
