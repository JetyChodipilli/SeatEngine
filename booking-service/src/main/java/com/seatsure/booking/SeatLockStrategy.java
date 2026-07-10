package com.seatsure.booking;import java.util.*;interface SeatLockStrategy{List<SeatHold>hold(Long show,Long user,List<Long>seats);String name();}
