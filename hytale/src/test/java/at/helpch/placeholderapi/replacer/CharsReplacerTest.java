/*
 * This file is part of PlaceholderAPI
 *
 * PlaceholderAPI
 * Copyright (c) 2015 - 2026 PlaceholderAPI Team
 *
 * PlaceholderAPI free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * PlaceholderAPI is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 */

package at.helpch.placeholderapi.replacer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import at.helpch.placeholderapi.expansion.PlaceholderExpansion;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import org.junit.jupiter.api.Test;

final class CharsReplacerTest {

    @Test
    void delegatesToHytaleExpansionAndPreservesExpansionParameters() {
        PlaceholderExpansion expansion = new PlaceholderExpansion() {
            @Override
            public String getIdentifier() {
                return "sample";
            }

            @Override
            public String getAuthor() {
                return "test";
            }

            @Override
            public String getVersion() {
                return "1";
            }

            @Override
            public String onPlaceholderRequest(PlayerRef player, String params) {
                return params;
            }
        };

        assertEquals("north_west", new CharsReplacer(Replacer.Closure.PERCENT).apply(
                "%SAMPLE_north_west%", null, identifier -> "sample".equals(identifier) ? expansion : null));
    }
}
