package zombie.gameStates;

public final class GameStateMachine {
    public GameState current = new GameLoadingState();
}

final class GameLoadingState extends GameState {}
