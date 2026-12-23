package dev.capsulearena.movement;

import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import dev.capsulearena.network.MovementControlInputPayload;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OrdinaryJumpDisplaySnapshotTest {
    @Test void displayAndUnavailablePayloadRoundTripWithoutRawAuthority(){
        var frame=new OrdinaryJumpDisplaySnapshot(new UUID(0,1),1,2,9,20,"10001",3,2,5,1,true,0);
        for(var display:List.of(frame,OrdinaryJumpDisplaySnapshot.unavailable())){
            var packet=new MovementControlInputPayload(false,false,false,false,false,0,0,
                    SourceJumpGaugeFrame.unavailable(0),display);
            var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
            try{
                MovementControlInputPayload.STREAM_CODEC.encode(buffer,packet);
                assertEquals(packet,MovementControlInputPayload.STREAM_CODEC.decode(buffer));
                assertEquals(0,buffer.readableBytes());
                assertEquals(display.received(30),OrdinaryJumpDisplaySnapshot.decode(display.received(30).encode()));
            }finally{buffer.release();}
        }
    }
    @Test void middleReleaseSurvivesRoundTripForBothAirStrafes(){
        for(int direction:new int[]{3,4}){
            var held=InputState.fromSourceDirection(direction,true,true,false,false,false);
            var release=InputState.fromSourceDirection(0,true,false,false,false,false);
            assertTrue(MovementControlInputPayload.hasTransientInput(held,release,held));
            assertFalse(MovementControlInputPayload.hasTransientInput(held,held,held));
            var display=OrdinaryJumpDisplaySnapshot.unavailable();
            var packet=new MovementControlInputPayload(true,false,true,false,false,direction,direction,
                    SourceJumpGaugeFrame.unavailable(0),display,0,true,false);
            var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
            try{
                MovementControlInputPayload.STREAM_CODEC.encode(buffer,packet);
                var decoded=MovementControlInputPayload.STREAM_CODEC.decode(buffer);
                assertEquals(packet,decoded);
                assertEquals(0,buffer.readableBytes());
            }finally{buffer.release();}
            assertThrows(IllegalArgumentException.class,()->new MovementControlInputPayload(
                    true,false,true,false,false,direction,direction,SourceJumpGaugeFrame.unavailable(0),
                    display,9,true,false));
        }
    }

    @Test void invalidEnumsAndNoAniOutsideEndAreRejected(){
        var id=new UUID(0,1);
        assertThrows(IllegalArgumentException.class,()->new OrdinaryJumpDisplaySnapshot(id,1,1,1,1,"10001",0,2,4,1,true,0));
        assertThrows(IllegalArgumentException.class,()->new OrdinaryJumpDisplaySnapshot(id,1,1,1,1,"10001",0,8,5,1,true,0));
        assertThrows(IllegalArgumentException.class,()->new OrdinaryJumpDisplaySnapshot(id,1,1,1,1,"10001",0,2,5,9,true,0));
    }
}
